package com.openroads.app

import com.openroads.physics.VehicleState
import com.openroads.physics.VehicleType
import com.openroads.procgen.RoadSample
import com.openroads.procgen.Vec3

enum class CameraMode(val displayName: String) {
    CHASE("Chase"),
    COCKPIT("Cockpit"),
    HOOD("Hood"),
    PHOTO_FREE_CAM("Photo Mode")
}

data class CameraTransform(val eye: Vec3, val target: Vec3, val fovDegrees: Float)

class CameraRig(var mode: CameraMode = CameraMode.CHASE) {
    var photoOrbitYaw: Float = 0.6f
    var photoOrbitPitch: Float = 0.22f
    var photoDistance: Float = 7.5f
    var photoFov: Float = 45f

    fun compute(road: RoadSample, vehicle: VehicleState, spec: VehicleType): CameraTransform {
        val carPos = road.center + road.right * vehicle.lateralOffset + Vec3(0f, 0.55f, 0f)
        return when (mode) {
            CameraMode.CHASE -> CameraTransform(
                eye = carPos - road.tangent * 8.2f + Vec3(0f, 3.0f, 0f),
                target = carPos + road.tangent * 10f + Vec3(0f, 1.0f, 0f),
                fovDegrees = 58f
            )
            CameraMode.COCKPIT -> {
                val eye = carPos + spec.cockpitOffset
                CameraTransform(
                    eye = eye,
                    target = eye + road.tangent * 18f - Vec3(0f, 0.4f, 0f),
                    fovDegrees = 66f
                )
            }
            CameraMode.HOOD -> {
                val eye = carPos + road.tangent * 1.1f + Vec3(0f, 0.95f, 0f)
                CameraTransform(
                    eye = eye,
                    target = eye + road.tangent * 20f,
                    fovDegrees = 64f
                )
            }
            CameraMode.PHOTO_FREE_CAM -> {
                val ox = kotlin.math.sin(photoOrbitYaw) * kotlin.math.cos(photoOrbitPitch) * photoDistance
                val oy = kotlin.math.sin(photoOrbitPitch) * photoDistance
                val oz = kotlin.math.cos(photoOrbitYaw) * kotlin.math.cos(photoOrbitPitch) * photoDistance
                CameraTransform(
                    eye = carPos + Vec3(ox, oy.coerceAtLeast(0.6f), oz),
                    target = carPos + Vec3(0f, 0.9f, 0f),
                    fovDegrees = photoFov
                )
            }
        }
    }
}
