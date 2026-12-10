//! BandDroid: the air mouse's pointer. Moves like a mouse by how the forearm's aim changes,
//! not by where it points. From Band Lab (qualiaware/BandLab, `lab.rs`), itself a port of
//! callbacked/kinesis `AirCursor.swift` (MIT, see LICENSE-kinesis), with its measured constants.

/// Raw gyro counts to degrees per second (kinesis: observed, not a datasheet value).
const GYRO_SCALE: f64 = 0.07;
/// A gap this long in a stream drops the movement across it.
const MAX_GAP: f64 = 0.5;
/// Near straight up or down the compass angle means nothing: it holds still there.
const STEEP_ELEVATION: f64 = 75.0;
/// The 1€ filter (Casiez, Roussel, Vogel 2012): heavy smoothing when nearly still, light when fast.
#[derive(Debug, Clone)]
struct OneEuro {
    min_cutoff: f64,
    beta: f64,
    value: Option<f64>,
    derivative: f64,
}

impl OneEuro {
    fn new(min_cutoff: f64, beta: f64) -> Self {
        Self { min_cutoff, beta, value: None, derivative: 0.0 }
    }

    fn smoothing(cutoff: f64, dt: f64) -> f64 {
        let tau = 1.0 / (2.0 * std::f64::consts::PI * cutoff);
        1.0 / (1.0 + tau / dt)
    }

    fn filter(&mut self, raw: f64, dt: f64) -> f64 {
        let Some(previous) = self.value.filter(|_| dt > 0.0) else {
            self.value = Some(raw);
            self.derivative = 0.0;
            return raw;
        };
        self.derivative += ((raw - previous) / dt - self.derivative) * Self::smoothing(1.0, dt);
        let cutoff = self.min_cutoff + self.beta * self.derivative.abs();
        let next = previous + (raw - previous) * Self::smoothing(cutoff, dt);
        self.value = Some(next);
        next
    }

    fn reset(&mut self) {
        self.value = None;
        self.derivative = 0.0;
    }
}

fn smoothstep(x: f64) -> f64 {
    let x = x.clamp(0.0, 1.0);
    x * x * (3.0 - 2.0 * x)
}

/// The multiplier on the pointer's speed at this arm speed (°/s): 0.6 when aiming slowly,
/// `fast` from 30 °/s.
pub fn acceleration(speed: f64, fast: f64) -> f64 {
    if !speed.is_finite() {
        return 0.6;
    }
    0.6 + (fast - 0.6) * smoothstep((speed - 2.0) / (30.0 - 2.0))
}

/// Where the forearm points: degrees around gravity (positive is to the left) and degrees
/// above the horizon. The quaternion is (w, x, y, z), band frame into a world whose +z is up;
/// the band's +y runs along the forearm, toward the hand on a right wrist and toward the
/// elbow on a left one (kinesis, measured 2026-09-24).
pub fn aim(q: [f32; 4], left: bool) -> Option<(f64, f64)> {
    let [w, x, y, z] = q.map(f64::from);
    let norm = w * w + x * x + y * y + z * z;
    if !norm.is_finite() || !(0.9..=1.1).contains(&norm) {
        return None;
    }
    let n = norm.sqrt();
    let (w, x, y, z) = (w / n, x / n, y / n, z / n);
    // The rotation's second column: where the band's +y lands in the world.
    let sign = if left { -1.0 } else { 1.0 };
    let fx = sign * 2.0 * (x * y - w * z);
    let fy = sign * (1.0 - 2.0 * (x * x + z * z));
    let fz = sign * 2.0 * (y * z + w * x);
    Some((fy.atan2(fx).to_degrees(), fz.clamp(-1.0, 1.0).asin().to_degrees()))
}

/// The signed difference of two angles in degrees, within ±180.
fn wrap(delta: f64) -> f64 {
    let mut d = delta % 360.0;
    if d > 180.0 {
        d -= 360.0;
    } else if d < -180.0 {
        d += 360.0;
    }
    d
}

/// Moves a pointer by how the forearm's aim changes, like a mouse, not by where it points.
#[derive(Debug, Clone)]
pub struct AirPointer {
    azimuth: OneEuro,
    elevation: OneEuro,
    unwrapped: Option<f64>,
    last_raw: (f64, f64),
    last_time: Option<f64>,
    aim: Option<(f64, f64)>,
    /// Rises with the gyro at once and falls over 150 ms, so smoothing can finish a quick move.
    gate_speed: f64,
    bias: [f64; 3],
    last_gyro: Option<f64>,
    /// Degrees per second the aim is turning, without wrist twist.
    pub speed: f64,
    accel_speed: f64,
    /// 0 is the most responsive, 1 the steadiest.
    pub steadiness: f64,
    /// The most a quick move multiplies the speed by.
    pub boost: f64,
    guard_until: f64,
    guard_speed: f64,
    /// Degrees not yet taken: (to the right, up).
    pending: (f64, f64),
}

impl Default for AirPointer {
    fn default() -> Self {
        Self {
            azimuth: OneEuro::new(1.2, 0.12),
            elevation: OneEuro::new(1.2, 0.12),
            unwrapped: None,
            last_raw: (0.0, 0.0),
            last_time: None,
            aim: None,
            gate_speed: 0.0,
            bias: [0.0; 3],
            last_gyro: None,
            speed: 0.0,
            accel_speed: 0.0,
            steadiness: 0.5,
            boost: 1.6,
            guard_until: f64::NEG_INFINITY,
            guard_speed: 0.0,
            pending: (0.0, 0.0),
        }
    }
}

impl AirPointer {
    /// Below `.0` °/s the arm counts as held still; above `.1` the pointer moves fully.
    /// Raised for 0.4 s after a pinch or release, which absorbs the drift that follows it.
    fn still(&self, time: f64) -> (f64, f64) {
        let low = 0.5 + 0.7 * self.steadiness.clamp(0.0, 1.0);
        let base = (low, low + 0.5);
        let strength = ((self.guard_until - time) / 0.4).clamp(0.0, 1.0);
        if strength <= 0.0 {
            return base;
        }
        let guard_low = self.guard_speed.max(3.5);
        let guard_high = guard_low + 2.5;
        let low = base.0 + (guard_low - base.0) * strength;
        let high = base.1 + (guard_high - base.1) * strength;
        (low, high.max(low + 0.1))
    }

    fn motion(&self, time: f64) -> f64 {
        let (low, high) = self.still(time);
        let judged = if time < self.guard_until { self.speed } else { self.gate_speed };
        smoothstep((judged - low) / (high - low))
    }

    /// A pinch or a release: absorb the drift that follows, and drop the smoothing's lag.
    pub fn guard_click(&mut self) {
        let Some(time) = self.last_time else { return };
        self.guard_until = time + 0.4;
        self.guard_speed = self.speed;
        let Some(azimuth) = self.unwrapped else { return };
        self.azimuth.reset();
        self.elevation.reset();
        self.aim = Some((self.azimuth.filter(azimuth, 0.0), self.elevation.filter(self.last_raw.1, 0.0)));
        self.pending = (0.0, 0.0);
    }

    /// One gyro sample in raw counts at `time` (the band's clock, seconds). Only its rate is used.
    pub fn gyro(&mut self, raw: [f64; 3], time: f64) {
        if !raw.iter().all(|v| v.is_finite()) {
            return;
        }
        let dt = self.last_gyro.map_or(0.0, |last| time - last);
        self.last_gyro = Some(time);
        if !(dt > 0.0 && dt < MAX_GAP) {
            return;
        }
        let corrected: [f64; 3] = std::array::from_fn(|i| raw[i] * GYRO_SCALE - self.bias[i]);
        let length = corrected.iter().map(|v| v * v).sum::<f64>().sqrt();
        // The resting offset drifts: learn it only while the arm is clearly still.
        if length < 0.8 {
            let learn = 1.0 - (-dt / 4.0).exp();
            for (bias, value) in self.bias.iter_mut().zip(corrected) {
                *bias += value * learn;
            }
        }
        // Body +y is the forearm: a rate around y is a twist, which never moves the pointer.
        let rate = (corrected[0] * corrected[0] + corrected[2] * corrected[2]).sqrt();
        self.speed += (rate - self.speed) * (1.0 - (-dt / 0.1).exp());
        self.accel_speed += (rate - self.accel_speed) * (1.0 - (-dt / 0.03).exp());
        self.gate_speed = self.speed.max(self.gate_speed * (-dt / 0.15).exp());
    }

    /// One aim sample at `time` (seconds, any steady clock). False after a gap, whose movement is dropped.
    pub fn orientation(&mut self, sample: (f64, f64), time: f64) -> bool {
        let gap = self.last_time.map_or(f64::INFINITY, |last| time - last);
        if gap <= 0.0 {
            return true;
        }
        self.last_time = Some(time);
        let (Some(unwrapped), true) = (self.unwrapped, gap <= MAX_GAP) else {
            self.azimuth.reset();
            self.elevation.reset();
            self.unwrapped = Some(sample.0);
            self.last_raw = sample;
            self.aim = Some((self.azimuth.filter(sample.0, 0.0), self.elevation.filter(sample.1, 0.0)));
            self.pending = (0.0, 0.0);
            return false;
        };
        let mut unwrapped = unwrapped;
        if sample.1.abs() < STEEP_ELEVATION {
            unwrapped += wrap(sample.0 - self.last_raw.0);
        }
        self.unwrapped = Some(unwrapped);
        self.last_raw = sample;
        let next = (self.azimuth.filter(unwrapped, gap), self.elevation.filter(sample.1, gap));
        if let Some(previous) = self.aim {
            let scale = self.motion(time) * acceleration(self.accel_speed, self.boost);
            // The compass angle grows to the left: the pointer's x grows to the right.
            self.pending.0 -= (next.0 - previous.0) * scale;
            self.pending.1 += (next.1 - previous.1) * scale;
        }
        self.aim = Some(next);
        true
    }

    /// Degrees of movement since the last call: (to the right, up).
    pub fn take(&mut self) -> (f64, f64) {
        std::mem::take(&mut self.pending)
    }

    #[allow(dead_code)]
    pub fn aim(&self) -> Option<(f64, f64)> {
        self.aim
    }

    pub fn reset(&mut self) {
        let (steadiness, boost) = (self.steadiness, self.boost);
        *self = Self { steadiness, boost, ..Self::default() };
    }
}
