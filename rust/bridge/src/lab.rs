//! BandDroid: Gesture Lab readings. Raw sEMG from the band (8 channels, 2048 Hz), a live level
//! per channel for the Lab screen, counts that tell whether the stream keeps up, every gesture
//! name the band sends (known or not), and recordings saved as CSV for working out new gestures.
//!
//! Levels: each channel's DC offset is tracked with a slow running mean and removed; the level
//! is the running mean of the absolute remainder over about 30 ms. ADC units, uncalibrated.
//!
//! Recording CSV (format 1), one row per sample or event:
//! `t_ms,kind,a,b,c,d,e,f,g,h`, where `t_ms` is the band's clock relative to the first EMG
//! sample of the recording and `kind` is `emg` (eight raw channel values), `gyro` (x, y, z in
//! raw counts; × 0.07 = °/s), `gesture` (`finger/action/derived` as the band named it) or
//! `mark` (a label from the app; time from the phone's clock mapped onto the band's).
//! Sample `i` of a 16-sample batch is placed at the batch timestamp + i / 2048 s.

use std::collections::BTreeMap;
use std::io::Write;

use band_core::events::{EmgBatch, EmgConfig, Event, GestureMessage};
use serde_json::json;

/// Time constants, in samples at 2048 Hz.
const DC_SAMPLES: f64 = 512.0;
const LEVEL_SAMPLES: f64 = 64.0;
/// The longest recording kept (seconds of EMG); later frames are dropped and counted.
pub const MAX_RECORDING_S: f64 = 120.0;
/// The window the delivered sample rate is measured over (seconds of phone time).
const RATE_WINDOW: f64 = 2.0;

#[derive(Default)]
struct Channel {
    mean: Option<f64>,
    level: f64,
    peak: f64,
}

impl Channel {
    fn feed(&mut self, value: u16) {
        let v = f64::from(value);
        let mean = self.mean.get_or_insert(v);
        *mean += (v - *mean) / DC_SAMPLES;
        self.level += ((v - *mean).abs() - self.level) / LEVEL_SAMPLES;
        self.peak = self.peak.max(self.level);
    }
}

enum Row {
    Emg { t_us: f64, values: [u16; EmgBatch::CHANNELS] },
    Gyro { t_us: f64, gyro: [f64; 3] },
    Gesture { t_us: f64, name: String },
    Mark { t_us: f64, label: String },
}

#[derive(Default)]
struct Recording {
    rows: Vec<Row>,
    first_us: Option<f64>,
    emg_samples: usize,
    dropped: usize,
    /// The band's clock and the phone's at the last EMG frame, to place marks.
    clock: Option<(f64, f64)>,
}

/// The Lab's view of the raw sEMG stream for one connection.
#[derive(Default)]
pub struct Lab {
    /// The app wants readings on (kept over reconnects by the app).
    pub wanted: bool,
    /// The band confirmed readings on.
    on: bool,
    config: Option<EmgConfig>,
    channels: [Channel; EmgBatch::CHANNELS],
    frames: usize,
    missed: usize,
    unreadable: usize,
    last_sequence: Option<u64>,
    /// Phone time and sample count of recent frames, for the delivered rate.
    recent: Vec<(f64, usize)>,
    seen: BTreeMap<String, usize>,
    error: Option<String>,
    recording: Option<Recording>,
    /// A finished recording, until it is saved or a new one starts.
    finished: Option<Recording>,
}

fn gesture_name(message: &GestureMessage) -> String {
    let derived = if message.derived_action.is_empty() { "-" } else { message.derived_action.as_str() };
    format!("{}/{}/{}", message.finger, message.action, derived)
}

impl Lab {
    pub fn on_event(&mut self, event: &Event, now: f64) {
        match event {
            Event::RawEmgConfiguration(config) => {
                self.config = Some(*config);
                if !config.is_supported() {
                    self.error = Some(format!(
                        "unsupported EMG format: {} Hz, {} channels, {} bit, {} per batch, encoding {}",
                        config.sample_rate, config.channels, config.adc_bits, config.samples_per_batch, config.encoding
                    ));
                }
            }
            Event::RawEmgState(on) => {
                self.on = *on;
                if *on {
                    self.error = None;
                }
            }
            Event::RawEmgFailure(message) => self.error = Some(message.clone()),
            Event::RawEmgFrame(payload) => self.frame(payload, now),
            Event::Motion { timestamp_us, gyro } => {
                if let Some(recording) = &mut self.recording
                    && recording.first_us.is_some()
                    && !full(recording)
                {
                    recording.rows.push(Row::Gyro { t_us: *timestamp_us as f64, gyro: *gyro });
                }
            }
            Event::Gesture(message) if !message.synthetic => {
                let name = gesture_name(message);
                *self.seen.entry(name.clone()).or_default() += 1;
                if let Some(recording) = &mut self.recording
                    && recording.first_us.is_some()
                {
                    recording.rows.push(Row::Gesture { t_us: message.timestamp_us as f64, name });
                }
            }
            _ => {}
        }
    }

    fn frame(&mut self, payload: &[u8], now: f64) {
        let Some(config) = self.config else {
            self.unreadable += 1;
            return;
        };
        let Ok(batch) = EmgBatch::parse(payload, &config) else {
            self.unreadable += 1;
            return;
        };
        self.on = true;
        self.frames += 1;
        if let Some(last) = self.last_sequence
            && batch.sequence > last + 1
        {
            self.missed += (batch.sequence - last - 1) as usize;
        }
        self.last_sequence = Some(batch.sequence);
        self.recent.push((now, EmgBatch::SAMPLES));
        self.recent.retain(|(t, _)| now - t <= RATE_WINDOW);
        let step = 1e6 / config.sample_rate as f64;
        for (i, sample) in batch.values.chunks_exact(EmgBatch::CHANNELS).enumerate() {
            for (channel, &value) in self.channels.iter_mut().zip(sample) {
                channel.feed(value);
            }
            if let Some(recording) = &mut self.recording {
                if full(recording) {
                    recording.dropped += 1;
                    continue;
                }
                let t_us = batch.timestamp_us as f64 + i as f64 * step;
                recording.first_us.get_or_insert(t_us);
                let mut values = [0u16; EmgBatch::CHANNELS];
                values.copy_from_slice(sample);
                recording.rows.push(Row::Emg { t_us, values });
                recording.emg_samples += 1;
            }
        }
        if let Some(recording) = &mut self.recording {
            recording.clock = Some((batch.timestamp_us as f64, now));
        }
    }

    /// The app asked for readings on or off; off clears the levels for the next time.
    pub fn set_wanted(&mut self, on: bool) {
        self.wanted = on;
        if !on {
            self.on = false;
            self.channels = Default::default();
            self.recent.clear();
            if let Some(recording) = self.recording.take() {
                self.finished = Some(recording);
            }
        }
    }

    pub fn record(&mut self, on: bool) {
        if on {
            self.finished = None;
            self.recording = Some(Recording::default());
        } else if let Some(recording) = self.recording.take() {
            self.finished = Some(recording);
        }
    }

    /// A label at phone time `now` (placed on the band's clock through the last EMG frame).
    pub fn mark(&mut self, label: &str, now: f64) {
        if let Some(recording) = &mut self.recording
            && let Some((band_us, phone)) = recording.clock
        {
            let label = label.replace([',', '\n', '\r'], " ");
            recording.rows.push(Row::Mark { t_us: band_us + (now - phone) * 1e6, label });
        }
    }

    pub fn status_json(&self, now: f64) -> String {
        let rate = self
            .recent
            .iter()
            .filter(|(t, _)| now - t <= RATE_WINDOW)
            .map(|(_, n)| *n)
            .sum::<usize>() as f64
            / RATE_WINDOW;
        let recording = self.recording.as_ref().or(self.finished.as_ref());
        json!({
            "wanted": self.wanted,
            "on": self.on,
            "config": self.config.map(|c| json!({"rate": c.sample_rate, "channels": c.channels, "supported": c.is_supported()})),
            "frames": self.frames,
            "missed": self.missed,
            "unreadable": self.unreadable,
            "rate": rate.round(),
            "levels": self.channels.iter().map(|c| (c.level * 10.0).round() / 10.0).collect::<Vec<_>>(),
            "peaks": self.channels.iter().map(|c| (c.peak * 10.0).round() / 10.0).collect::<Vec<_>>(),
            "recording": self.recording.is_some(),
            "recorded_s": recording.map(|r| r.emg_samples as f64 / 2048.0).unwrap_or(0.0),
            "saveable": self.finished.as_ref().is_some_and(|r| r.emg_samples > 0),
            "seen": self.seen.iter().map(|(name, count)| json!({"name": name, "count": count})).collect::<Vec<_>>(),
            "error": self.error,
        })
        .to_string()
    }

    /// Write the finished recording as CSV (see the module docs).
    pub fn save(&self, out: &mut impl Write, header: &str) -> std::io::Result<()> {
        let Some(recording) = &self.finished else {
            return Err(std::io::Error::other("no recording to save"));
        };
        let first = recording.first_us.unwrap_or(0.0);
        writeln!(out, "# BandDroid EMG recording, format 1")?;
        for line in header.lines() {
            writeln!(out, "# {line}")?;
        }
        if recording.dropped > 0 {
            writeln!(out, "# {} samples past {MAX_RECORDING_S} s were not kept", recording.dropped)?;
        }
        writeln!(out, "t_ms,kind,a,b,c,d,e,f,g,h")?;
        let mut rows: Vec<&Row> = recording.rows.iter().collect();
        rows.sort_by(|a, b| time(a).total_cmp(&time(b)));
        for row in rows {
            let t = (time(row) - first) / 1000.0;
            match row {
                Row::Emg { values, .. } => {
                    write!(out, "{t:.3},emg")?;
                    for v in values {
                        write!(out, ",{v}")?;
                    }
                    writeln!(out)?;
                }
                Row::Gyro { gyro, .. } => writeln!(out, "{t:.3},gyro,{},{},{}", gyro[0], gyro[1], gyro[2])?,
                Row::Gesture { name, .. } => writeln!(out, "{t:.3},gesture,{name}")?,
                Row::Mark { label, .. } => writeln!(out, "{t:.3},mark,{label}")?,
            }
        }
        Ok(())
    }
}

fn full(recording: &Recording) -> bool {
    recording.emg_samples as f64 >= MAX_RECORDING_S * 2048.0
}

fn time(row: &Row) -> f64 {
    match row {
        Row::Emg { t_us, .. } | Row::Gyro { t_us, .. } | Row::Gesture { t_us, .. } | Row::Mark { t_us, .. } => *t_us,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn config() -> EmgConfig {
        EmgConfig { sample_rate: 2048, channels: 8, adc_bits: 16, samples_per_batch: 16, encoding: 0 }
    }

    /// A raw sEMG payload: sequence, timestamp and 16 × 8 values from `value(sample, channel)`.
    fn payload(sequence: u64, timestamp_us: u64, value: impl Fn(usize, usize) -> u16) -> Vec<u8> {
        let mut bytes = Vec::new();
        for s in 0..16 {
            for c in 0..8 {
                bytes.extend(value(s, c).to_le_bytes());
            }
        }
        let mut out = vec![0x08];
        varint(&mut out, sequence);
        out.push(0x10);
        varint(&mut out, timestamp_us);
        out.extend([0x1a, 0x80, 0x02]);
        out.extend(bytes);
        out
    }

    fn varint(out: &mut Vec<u8>, mut v: u64) {
        loop {
            let byte = (v & 0x7f) as u8;
            v >>= 7;
            if v == 0 {
                out.push(byte);
                return;
            }
            out.push(byte | 0x80);
        }
    }

    fn gesture(finger: &str, action: &str) -> Event {
        Event::Gesture(GestureMessage {
            sequence: 1,
            timestamp_us: 1_004_000,
            finger: finger.into(),
            action: action.into(),
            derived_action: String::new(),
            synthetic: false,
            received_at: 0.0,
        })
    }

    #[test]
    fn a_busy_channel_reads_higher_than_a_quiet_one() {
        let mut lab = Lab::default();
        lab.on_event(&Event::RawEmgConfiguration(config()), 0.0);
        for n in 0..200u64 {
            let frame = payload(n, n * 7812, |s, c| if c == 3 && s % 2 == 0 { 34000 } else if c == 3 { 31500 } else { 32768 });
            lab.on_event(&Event::RawEmgFrame(frame), n as f64 / 128.0);
        }
        let status: serde_json::Value = serde_json::from_str(&lab.status_json(200.0 / 128.0)).unwrap();
        let levels: Vec<f64> = status["levels"].as_array().unwrap().iter().map(|v| v.as_f64().unwrap()).collect();
        assert!(levels[3] > 1000.0, "{levels:?}");
        assert!(levels[0] < 1.0, "{levels:?}");
        assert_eq!(status["frames"], 200);
        assert_eq!(status["missed"], 0);
        assert!(status["on"].as_bool().unwrap());
    }

    #[test]
    fn gaps_in_the_sequence_count_as_missed_frames() {
        let mut lab = Lab::default();
        lab.on_event(&Event::RawEmgConfiguration(config()), 0.0);
        for n in [1u64, 2, 5, 6] {
            lab.on_event(&Event::RawEmgFrame(payload(n, n * 7812, |_, _| 32768)), 0.0);
        }
        let status: serde_json::Value = serde_json::from_str(&lab.status_json(0.0)).unwrap();
        assert_eq!(status["missed"], 2);
    }

    #[test]
    fn frames_before_the_configuration_are_not_read() {
        let mut lab = Lab::default();
        lab.on_event(&Event::RawEmgFrame(payload(1, 0, |_, _| 1)), 0.0);
        let status: serde_json::Value = serde_json::from_str(&lab.status_json(0.0)).unwrap();
        assert_eq!(status["unreadable"], 1);
        assert_eq!(status["frames"], 0);
    }

    #[test]
    fn every_gesture_name_is_counted_including_unknown_ones() {
        let mut lab = Lab::default();
        lab.on_event(&gesture("index", "tap"), 0.0);
        lab.on_event(&gesture("index", "tap"), 0.0);
        lab.on_event(&gesture("unrecognized:9", "unrecognized:4"), 0.0);
        let status: serde_json::Value = serde_json::from_str(&lab.status_json(0.0)).unwrap();
        let seen = status["seen"].as_array().unwrap();
        assert_eq!(seen.len(), 2);
        assert_eq!(seen[0]["name"], "index/tap/-");
        assert_eq!(seen[0]["count"], 2);
        assert_eq!(seen[1]["name"], "unrecognized:9/unrecognized:4/-");
    }

    #[test]
    fn a_recording_saves_samples_gestures_and_marks_in_time_order() {
        let mut lab = Lab::default();
        lab.on_event(&Event::RawEmgConfiguration(config()), 0.0);
        lab.record(true);
        lab.on_event(&Event::RawEmgFrame(payload(1, 1_000_000, |s, c| (s * 8 + c) as u16)), 10.0);
        lab.on_event(&gesture("index", "tap"), 10.0);
        lab.on_event(&Event::Motion { timestamp_us: 1_002_000, gyro: [1.0, 2.0, 3.0] }, 10.0);
        lab.on_event(&Event::RawEmgFrame(payload(2, 1_007_812, |_, _| 7)), 10.008);
        lab.mark("snap, twice", 10.010);
        lab.record(false);
        let mut out = Vec::new();
        lab.save(&mut out, "wrist right").unwrap();
        let text = String::from_utf8(out).unwrap();
        let lines: Vec<&str> = text.lines().collect();
        assert_eq!(lines[0], "# BandDroid EMG recording, format 1");
        assert_eq!(lines[1], "# wrist right");
        assert_eq!(lines[2], "t_ms,kind,a,b,c,d,e,f,g,h");
        assert_eq!(lines[3], "0.000,emg,0,1,2,3,4,5,6,7");
        assert_eq!(lines.iter().filter(|l| l.contains(",emg,")).count(), 32);
        let gyro = lines.iter().position(|l| l.ends_with(",gyro,1,2,3")).unwrap();
        let tap = lines.iter().position(|l| l.ends_with(",gesture,index/tap/-")).unwrap();
        assert!(gyro < tap);
        assert!(lines[tap].starts_with("4.000,"));
        assert!(lines.contains(&"9.812,mark,snap  twice"));
        let status: serde_json::Value = serde_json::from_str(&lab.status_json(10.1)).unwrap();
        assert_eq!(status["saveable"], true);
        assert_eq!(status["recording"], false);
    }

    #[test]
    fn nothing_to_save_before_a_recording() {
        let lab = Lab::default();
        assert!(lab.save(&mut Vec::new(), "").is_err());
    }

    #[test]
    fn turning_readings_off_ends_a_recording_and_clears_the_levels() {
        let mut lab = Lab::default();
        lab.set_wanted(true);
        lab.on_event(&Event::RawEmgConfiguration(config()), 0.0);
        lab.record(true);
        lab.on_event(&Event::RawEmgFrame(payload(1, 0, |s, _| if s % 2 == 0 { 40000 } else { 30000 })), 0.0);
        lab.set_wanted(false);
        let status: serde_json::Value = serde_json::from_str(&lab.status_json(0.0)).unwrap();
        assert_eq!(status["recording"], false);
        assert_eq!(status["saveable"], true);
        assert_eq!(status["levels"][0], 0.0);
    }
}
