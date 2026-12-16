var PULL_PUSH_STEPS = 21
var PIZZ_FRAMES = 7

function onNoteOn(context) {
    if (context.getInt("variantId", 0) === 0) {
        if (!context.isLooping()) {
            context.loop(50)
        }
    } else {
        context.play(PIZZ_FRAMES, 17, 180)
    }
}

function onNoteOff(context) {
    // 拨弦动作自然结束，拉弓在最后一个音松开时停下。
    if (context.isLooping() && !context.hasNotes()) {
        context.stop(180)
    }
}

function getPlayPose(context) {
    var variantId = context.getInt("variantId", 0)

    if (variantId === 0) {
        var bowStep = context.getInt("step", 0)
        var isPull = context.getBool("isPull", true)

        var newStep, newIsPull
        if (isPull) {
            newStep = bowStep + 1
            newIsPull = true
            if (newStep >= PULL_PUSH_STEPS - 1) {
                newStep = PULL_PUSH_STEPS - 1
                newIsPull = false
            }
        } else {
            newStep = bowStep - 1
            newIsPull = false
            if (newStep <= 0) {
                newStep = 0
                newIsPull = true
            }
        }
        context.setInt("step", newStep)
        context.setBool("isPull", newIsPull)

        var bowRot = -0.8 + (newStep / (PULL_PUSH_STEPS - 1)) * 0.5
        var bias = (bowRot + 0.8) / 0.5

        var bowBuilder = createPoseBuilder()
        bowBuilder.setLeftArmRotation(-1.2, null, -0.8)
        bowBuilder.setRightArm(
            -1.75 + bias * 0.25, bowRot, 0,
            -4.0 - bias * 2, null, -1.5 + bias * 2
        )
        return bowBuilder
    } else {
        var pizzRot = 0.24 * context.getFrame() / Math.max(1, PIZZ_FRAMES - 1)
        var pizzBuilder = createPoseBuilder()
        pizzBuilder.setLeftArmRotation(-1.2, null, -0.8)
        pizzBuilder.setRightArm(
            -1.9 - pizzRot, -0.9, 0,
            -4.0, null, -1.0
        )
        return pizzBuilder
    }
}

function getHoldPose() {
    return null
}
