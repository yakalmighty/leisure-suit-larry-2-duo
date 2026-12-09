# Rebuild the SCI-only runtime

The starting tree is [ScummVM libretro e0ddc60bfabb1efdf1e135006c8914ca59d0596c](https://github.com/libretro/scummvm/tree/e0ddc60bfabb1efdf1e135006c8914ca59d0596c). Apply `room-id.patch` and `windows-core-build.patch` from its root with `git apply`.

Place that checkout and Android NDK r27c at paths without spaces. In `backends/platform/libretro/deps`, unpack the pinned `libretro-common` and `libretro-deps` archives into directories with those exact names. Their revisions are recorded in `dependencies.mk`. The Windows patch disables automatic Git dependency checkout, so both directories must exist before building.

From Git Bash, enter `backends/platform/libretro/scripts` and run `./configure_engines.sh ABSOLUTE_LIBRETRO_DIR ABSOLUTE_SCUMMVM_DIR 1 0 1` using Git Bash paths. Copy the section of the ScummVM root's `Makefile.common` after `-include engines/engines.mk` and before the next `###` divider to `backends/platform/libretro/shared_modules.mk`.

From `backends/platform/libretro`, run `ndk-build.cmd APP_ABI=arm64-v8a APP_PLATFORM=android-26 APP_SHORT_COMMANDS=true LITE=1 USE_MAD=0`. Use `libs/arm64-v8a/libretro.so` as the Android app build's `-Core` input. The library exports `retro_organizer_room` and `retro_organizer_inventory`. The bottom 32 bits of the inventory snapshot identify carried items. The high 32 bits identify items displaced from their original owner. Both use the SCI inventory view number minus one as the bit index.

The organizer requests lifecycle saves through `retro_organizer_request_resume` and polls `retro_organizer_resume_result`. The SCI VM writes the staging save when the player has control. The frontend publishes it with an atomic rename. Slots 1000 and 1001 are reserved for this internal save and sit outside the manual save list.

`retro_organizer_awards` exposes one-time SCI point flags from the supported English DOS data. Bits 0–9 correspond to globals 471–480. Bit 10 reports the lifeboat timer switch. The organizer combines those flags with inventory and chapter milestones.
