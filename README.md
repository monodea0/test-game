# Open Roads Kotlin

An endless, solo zen driving game built for **Android** in **Kotlin** using **Google Filament** (OpenGL ES 3.2 / Vulkan-ready PBR rendering). Inspired by *Slow Roads*, designed for higher geometric detail, richer atmospheric effects, and strictly solo exploration—no other cars on the road, only subtle wildlife.

## Key Features

- **High-Poly Procedural World (`:core-procgen`)**
  - Endless Catmull-Rom road spline with elevation limits, banking, guardrails, arched **bridges**, and mountain **tunnels**.
  - Multi-octave Simplex noise terrain chunks with adaptive roadbed flattening and smooth skirt blending.
  - Seamless biome transitions: **Highland Meadow**, **Alpine Pass**, **Desert Canyon**, and **Autumn Forest**.
  - **Strictly solo driving** — zero AI traffic; subtle roadside wildlife (soaring birds, grazing deer & foxes).
- **Vehicle Physics & Fleet (`:core-physics`)**
  - Three selectable vehicles: **GT Coupe**, **Alpine SUV**, and **Vintage Roadster**.
  - 4-corner spring-damper suspension model, body roll/pitch, tire slip & wet-road grip modulation.
  - Built-in **Autopilot / Cruise Control** for hands-free scenic drives.
- **PBR Rendering & Immersion (`:app`)**
  - Google Filament engine with ACES tone mapping, IBL sky lighting, exponential height fog, and real-time day-night cycle.
  - Dynamic weather: Clear, Mist, Rain (wet road roughness & rain streaks), and Snow.
  - Camera modes: Chase, **Cockpit** (with steering wheel & rear-view mirror target), Hood, and **Photo Mode / Free-Cam**.
  - Procedural ambient audio synthesized directly via Android `AudioTrack` (engine hum, wind, tire noise, rain, distant bird calls).

## Project Structure

```text
open-roads-kotlin/
├── .github/workflows/android-ci.yml   # Automated JVM tests & APK build
├── core-procgen/                      # Pure Kotlin terrain, spline, biome, wildlife engine + tests
├── core-physics/                      # Pure Kotlin vehicle specs, suspension & autopilot + tests
├── app/                               # Android native app with Filament PBR renderer & UI
├── gradle/libs.versions.toml          # Version catalog
└── settings.gradle.kts
```

## Getting Started

1. **Create a GitHub repository** and push this project:
   ```bash
   git init
   git add .
   git commit -m "Initial commit: Open Roads Kotlin (Filament + procedural world)"
   git branch -M main
   git remote add origin https://github.com/<your-username>/open-roads-kotlin.git
   git push -u origin main
   ```
2. **Open in Android Studio** (Ladybug or newer) with JDK 17 and Android SDK 35.
3. Let Gradle sync, or run tests locally with:
   ```bash
   gradle :core-procgen:test :core-physics:test
   ```
4. Build and run `:app` on a physical Android device supporting OpenGL ES 3.2 (recommended for smooth high-poly Filament PBR performance).

## Next Steps for High-Poly Assets

Drop `.glb` models exported from Blender into `app/src/main/assets/models/`:
- `vehicles/gt_coupe.glb` (chassis, wheel nodes, interior, headlights)
- `vehicles/alpine_suv.glb`
- `vehicles/vintage_roadster.glb`
- `wildlife/deer.glb`, `wildlife/bird.glb`, `wildlife/fox.glb`
- `props/pine_lod0.glb`, `props/rock_moss.glb`, `props/road_sign.glb`

Compile Filament PBR materials with `matc` into `app/src/main/assets/materials/` for custom wet-asphalt clearcoat shaders and triplanar terrain texturing.

## License

MIT — see [LICENSE](LICENSE).
