# Build inputs and releases

## Update dependencies

The [version catalog](gradle/libs.versions.toml) holds build plugins, mod versions and annotation processor libraries. [settings.gradle.kts](settings.gradle.kts) pins the toolchain resolver. [build.gradle.kts](build.gradle.kts) selects artifact classifiers, the Minecraft target and the source revision of the Serene Seasons library.

Gradle locks the compile, runtime, annotation processor and game-test mod classpaths. The [verification metadata](gradle/verification-metadata.xml) records SHA-256 digests of artifacts and metadata resolved by Gradle. These files do not cover libraries downloaded independently by mods at startup.

1. Change the intended version and check the upstream compatibility notes. Update Battlegear and Backhand together when required. Check the minimum GTNHLib version requested by NEI at server startup.
2. Resolve and record the new graph on a trusted machine.

   ```sh
   ./gradlew setupCIWorkspace build gameTestClasses --write-locks --write-verification-metadata sha256
   ```

3. Review the catalog, lockfile and checksum diffs. Compare new hashes with upstream publications where available. Investigate changed bytes for an existing version before accepting them. Generated checksums record the files you downloaded.
4. Repeat the build without write flags and run the [server checks](CONTRIBUTING.md#testing). Keep new platform-specific hashes tied to exact artifacts.

For wrapper upgrades, run the wrapper task twice with the chosen version and its official binary distribution checksum. Compare the wrapper JAR with the [Gradle release checksums](https://gradle.org/release-checksums/). Commit the generated scripts, properties and wrapper JAR together. Keep the Java 8 game target separate from the daemon JDK.

## Prepare a release

1. Choose an unused numeric version such as `2.8.15.5`. Set `version` in [build.gradle.kts](build.gradle.kts). Gradle supplies the version to Forge, NEI and `mcmod.info`.
2. Review the commits since the last release. Note any dependency, save or configuration changes that players need to know about.
3. Build from a clean checkout and run the checks below. The package command needs Python 3 and an empty staging directory. Replace the example version with the intended tag.

   ```sh
   ./gradlew setupCIWorkspace build gameTestClasses
   python3 .github/scripts/check-build.py package --tag 2.8.15.5
   bash .github/scripts/test-server.sh
   ```

4. Install the staged plain JAR in a Forge 1.7.10 instance with UniMixins. Check a client and a dedicated server, including loading a copy of a previous save. Horizon-QA runs against development classes. The archive checks inspect the reobfuscated JAR separately.
5. Commit the version change. After CI passes, create and push an annotated tag at the approved commit using the exact project version without a `v` prefix. Pushing this tag starts publication.

## What gets published

[Release](.github/workflows/release.yml) calls the shared [build workflow](.github/workflows/gradle.yml) at the tagged commit. A tag mismatch, invalid archive or failed test blocks publication. Only the publish job has write access. It downloads the same staged files, checks `SHA256SUMS` and creates a GitHub release with generated notes. Review the published notes and add any required upgrade instructions on GitHub.

The plain JAR is for players. The other archives contain development classes, sources and Javadoc. If a release fails, inspect the failed job and the three Horizon-QA reports before retrying. Check whether a release or partial upload already exists. Keep published tags immutable.
