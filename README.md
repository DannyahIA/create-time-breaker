# Create: Time Breaker

Addon for [Create](https://github.com/Creators-of-Create/Create) on Minecraft 1.21.1 (NeoForge): a rotation-powered particle accelerator that bends time. See the [design](DESIGN.md).

## Running

```
./gradlew runClient
```

The first run downloads Gradle, a JDK 21 and Minecraft, so it takes a few minutes.

The GameTests (ring detection, injector activation) run on a headless server that closes by itself at the end:

```
./gradlew runGameTestServer
```

The project needs to live in a short path (for example `C:\Users\<you>\Documents\Projects\create-time-breaker`). On very long paths, Windows prevents NeoForge from running its setup processes.
