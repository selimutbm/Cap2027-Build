# Cap2027 Android lab

Self-contained, synthetic Android variant to test usage reconstruction, rules, local DNS, journal models and workout storage. No production signing, dependency on another checkout or user files. This is a lab application. Its six DNS fixtures use reserved names and do not provide real protection. Do not enter personal data.

On a disposable Ubuntu Android runner with Android 17 (API 37) as the required emulator runtime, SDK platforms 35 and 36 for compilation, Java 17, Gradle 8.11.1 and Node 22.13 or newer, run `bash ci/build.sh`, then `bash ci/device.sh` with KVM. The latter creates a disposable emulator and changes settings on that virtual device. Never run with an attached phone. The upgrade fixture installs the pinned public Alpha before the new candidate. Timings are smoke checks, not a battery or production benchmark.

The workflow checks an unsigned release build, prints its digest and discards all binaries with the runner. The debug fixture, target and instrumentation share a temporary test certificate. The independent DNS test client uses its own throwaway test key. No artifact is promoted. System typefaces, silent audio, synthetic goals and sample histories replace presentation resources and production defaults. Exercise movies are omitted.

## Third-party components

AndroidX, Kotlin, coroutines, KSP, Guava and ZXing Android Embedded are referenced as build dependencies under Apache 2.0. JUnit 4 is used for testing under EPL 1.0. No third-party library binaries are distributed here. The basic generic nutrient values reference USDA FoodData Central (CC0). Open Food Facts product data is not bundled. Domain updates refer to Block List Project, with no dataset redistributed in this repository. No permission to redistribute other media or this project's code is implied by these notices.
