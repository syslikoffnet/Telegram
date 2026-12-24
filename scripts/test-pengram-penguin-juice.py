#!/usr/bin/env python3
"""Guards: penguin secondary motion — the difference between a stone toy and
a living one. Anticipation crouch before jumps, per-wing phase-shifted
motion with spin trail/flare springs, tuft+accessory lag spring, shaped
and occasionally doubled blinks, gaze that follows the finger, idle
glances and stretches. All of it must stay allocation-free in update()."""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
BASE = ROOT / "TMessagesProj/src/main/java/org/telegram"

def read(rel):
    return (BASE / rel).read_text(encoding="utf-8")

def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond:
        raise AssertionError(name)

v = read("ui/Components/PengramPenguinView.java")

# anticipation: crouch first, launch second
check("jump starts with a short crouch", "crouchTimer = 0.085f;" in v)
check("crouch deepens smoothly", "anticipation = Math.min(1f, anticipation + dt * 11f);" in v)
check("launch stretches upward", "jumpVelocity = 3.55f;" in v and "squash = -0.14f;" in v)
check("crouch pose widened+lowered in draw",
      "anticipation * 0.17f" in v and "anticipation * 0.21f" in v)
check("sleep clears pending crouch", "crouchTimer = 0;" in v)

# per-wing motion with phase shift, trail and flare springs
check("wings are independent", "wingLeftAngle" in v and "wingRightAngle" in v)
check("dance wings phase-shifted", "Math.sin(time * 17f + 0.9f)" in v)
check("wing trail spring", "wingTrailVel += (42f * (trailTarget - wingTrail) - 6.5f * wingTrailVel) * dt;" in v)
check("centrifugal flare", "flareTarget = Math.max(0f, Math.min(20f, Math.abs(velocity) * 0.02f));" in v)
check("wing draw signs incl. trail+flare",
      "-wingLeftAngle - wingFlare + wingTrail" in v and "wingRightAngle + wingFlare + wingTrail" in v)

# tuft/accessory lag spring around its base pivot
check("lag spring underdamped", "lagVel += (52f * (lagTarget - lagAngle) - 5.2f * lagVel) * dt;" in v)
check("lag drawn around pivot 1.05", v.count("Matrix.translateM(model, 0, 0, 1.05f, 0);") >= 1
      and v.count("Matrix.translateM(model, 0, 0, -1.05f, 0);") >= 1)
check("launch kicks the lag spring", "lagVel -= 26f;" in v)

# shaped blink + occasional double blink
check("blink closes fast, opens smooth",
      "blink = 1f - (1f - q) * (1f - q);" in v and "blink = 1f - q * q * (3f - 2f * q);" in v)
check("occasional double blink", "blinkTimer = 0.42f;" in v)
check("robotic sine blink gone", "(float) Math.sin(p * Math.PI)" not in v)

# gaze follows the finger while touching
check("gaze hook on down+move",
      "lookAtPoint(event.getX(), event.getY());" in v and "lookAtPoint(x, event.getY());" in v)
check("gaze hold suppresses random saccades", "if (!sleeping && gazeHold <= 0) {" in v)
check("gaze released on up", "gazeHold = 0f;" in v)

# idle life: glances around and stretches
check("idle glance timer+target",
      "glanceYawTarget = ((float) Math.random() - 0.5f) * 11f;" in v)
check("glance applied to body yaw", "angle + idleTilt + glanceYaw" in v)
check("stretch event exists", "stretchT = 1.15f;" in v and "stretchPose * 0.05f" in v)
check("happy squint while stretching", "stretchPose * 0.35f" in v)

print("\nALL PASSED")
