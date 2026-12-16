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

        var bowRot = -0.25 + (newStep / (PULL_PUSH_STEPS - 1)) * 0.5
        var bias = (bowRot + 0.25) / 0.5

        var bowBuilder = createPoseBuilder()
        bowBuilder.setRightArm(
            -1.1 - bias * 0.05, bowRot, 0,
            null, 5.0, -3.8 + bias * 4.3
        )
        return bowBuilder
    } else {
        var pizzRot = 0.24 * context.getFrame() / Math.max(1, PIZZ_FRAMES - 1)
        var pizzBuilder = createPoseBuilder()
        pizzBuilder.setLeftArmPosition(null, null, 2.3)
        pizzBuilder.setRightArm(
            -1.5 - pizzRot, -0.8, 0,
            null, 5.0, -3.5
        )
        return pizzBuilder
    }
}

function getHoldPose(context) {
    if (!context.isOffHand()) {
        return null
    }    var holdBuilder = createPoseBuilder()
    holdBuilder.setLeftArm(-2.0, 0, 0.1, 3.2, null, 1.0)
    return holdBuilder
}
