# Product

<!-- impeccable:product-schema 1 -->

## Platform

adaptive

A desktop, client-side Minecraft mod for Fabric on the JVM. Aperture uses the same Apple-inspired visual language on Linux, macOS and Windows; System Appearance follows the host's light/dark preference. It is not a website, mobile application or replacement operating system.

## Users

- Minecraft players who want a polished, comfortable client with useful visual and local utility features, without unnecessary distractions from gameplay.
- Developers building new visual features with Aperture's reusable rendering and UI primitives.

The client and the framework are both first-class goals. Design quality takes priority when choosing what to add or refine. No narrower player demographic or commercial audience has been established.

## Product Purpose

Make Minecraft feel like a cohesive, thoughtfully designed desktop application while retaining Minecraft's familiar workflows. Provide a visual foundation that lets new modules share consistent behavior, appearance and rendering rather than building isolated interfaces.

Success means players can understand and use the actual features immediately, the game remains recognizable, and new interfaces feel like parts of Aperture rather than unrelated effects.

## Positioning

Aperture is not merely a themed menu or a collection of visual modules. It combines an Apple-inspired interaction model with its own 2D and 3D rendering foundation, optical glass materials, animation system, typed settings and local utility interfaces. Its role is both a Minecraft client and a reusable visual framework.

## Operating Context

- Players switch between gameplay, the main menu, Minecraft settings, Spotlight, module inspectors and Dynamic Island.
- Use familiar Minecraft navigation, keyboard controls, cursor interaction and existing settings. Any new presentation must preserve access to the underlying functions.
- Work on the existing Fabric 26.4.1, Kotlin, Orbit and JDK 25 codebase. Implement reusable rendering in Kotlin; keep Java for necessary Minecraft mixins and test probes.
- Evaluate actual in-game screenshots and interactions at realistic resolutions and GUI scales. Automated checks and a successful build establish correctness, not visual approval. Keep builds lightweight and use CI when local memory is constrained.

## Capabilities and Constraints

- Existing features include Spotlight search, module inspection, local timer/stopwatch/calculator, Dynamic Island activities and media controls, screenshot preview, native-widget styling, and a 3D render foundation.
- Setup Assistant has three separate steps: System/Dark/Light appearance, Frosted Glass/Liquid Glass material, and shared blur strength. Preserve existing choices and configuration migration.
- Use actual local rendering and the existing shared material/animation primitives. Preserve the independence of optical refraction and blur strength, and respect Reduced Motion.
- Retain native Minecraft behavior, keyboard focus, navigation, localization, and meaningful fallbacks. Do not introduce fake login/authentication, hidden automation, or unrelated features.
- The maintainer's compact one-space Kotlin formatting and comment-free code style are intentional. Preserve FunctionRegistry and avoid unrelated refactors.
- The main-menu/Lock Screen composition is not approved yet. Its desktop-style dock was judged too isolated, and leaving the center empty made the screen feel like wallpaper rather than a game launcher. A focused alternative still needs visual validation.

## Brand Commitments

- Name: Aperture.
- Apple-inspired (especially macOS Tahoe and visionOS) rather than a generic gaming UI or a literal operating-system clone.
- Treat minimalism as deliberate hierarchy and clarity, not simply empty space. Use Liquid Glass where the material makes interaction and layering understandable.
- Preserve the existing project's identity and render infrastructure. Do not add a feature simply because it resembles an Apple feature; it must serve a Minecraft workflow.

## Evidence on Hand

- README.md describes existing user-visible capabilities and runtime behavior.
- src/client/kotlin/why/nully/cry/client/appkit contains existing UI implementations; graphics contains renderer, materials, animation, and MSDF text.
- tests contains verification probes integrated with Gradle check; GitHub Actions builds the project.
- The maintainer has supplied direct in-game visual feedback and screenshots. No user study, quantitative performance benchmark or broad audience evidence has been established; do not invent them.

## Product Principles

1. Design quality is a product requirement, not decoration.
2. Start from the player's job and make the hierarchy self-evident.
3. Reuse shared primitives so different surfaces feel like one client.
4. Preserve Minecraft functionality and predictable input; visual changes must never get in the way of navigation.
5. Favor fewer well-executed features; verify visual quality in the actual game before treating a design as finished.
