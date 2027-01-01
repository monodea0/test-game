package com.openroads.physics

import com.openroads.procgen.Vec3

enum class VehicleType(
    val displayName: String,
    val maxSpeedKmh: Float,
    val accelRate: Float,
    val brakeRate: Float,
    val grip: Float,
    val suspensionStiffness: Float,
    val suspensionDamping: Float,
    val cockpitOffset: Vec3,
    val bodyColorHex: Int
) {
    GT_COUPE(
        displayName = "GT Coupe",
        maxSpeedKmh = 185f,
        accelRate = 11.5f,
        brakeRate = 19.0f,
        grip = 1.15f,
        suspensionStiffness = 38f,
        suspensionDamping = 6.2f,
        cockpitOffset = Vec3(0f, 1.08f, -0.2f),
        bodyColorHex = 0xD94E3B
    ),
    ALPINE_SUV(
        displayName = "Alpine SUV",
        maxSpeedKmh = 148f,
        accelRate = 8.8f,
        brakeRate = 16.5f,
        grip = 1.05f,
        suspensionStiffness = 28f,
        suspensionDamping = 4.9f,
        cockpitOffset = Vec3(0f, 1.48f, -0.15f),
        bodyColorHex = 0x3D6A5E
    ),
    VINTAGE_ROADSTER(
        displayName = "Vintage Roadster",
        maxSpeedKmh = 160f,
        accelRate = 10.2f,
        brakeRate = 14.8f,
        grip = 0.96f,
        suspensionStiffness = 24f,
        suspensionDamping = 4.2f,
        cockpitOffset = Vec3(0f, 1.02f, -0.3f),
        bodyColorHex = 0x2E5378
    )
}
