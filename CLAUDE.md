# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Test Commands

```bash
mvn clean install          # Full build with tests
mvn clean compile          # Compile only (fast check)
mvn clean test             # Compile + run tests
mvn test -pl ph-scuba-core # Run tests for a single module
mvn test -pl ph-scuba-core -Dtest=XsdContentValidatorTest  # Run a single test class
```

Java 17+ and Maven 3.9+ required. No linter or formatter configured separately - formatting is enforced by the parent POM (`com.helger:parent-pom`).

## Spelling

Use lowercase "scuba" or "ph-scuba" everywhere in prose, Javadoc, POM descriptions, and wiki. Uppercase "SCUBA" is only used once at the top of the README as the abbreviation expansion.

## Code Conventions (ph-* ecosystem)

- **Package root:** `com.helger.scuba`
- **Naming prefixes:** `I` for interfaces, `C` for constants classes, `E` for enums
- **Null safety:** JSpecify annotations (`@NonNull`, `@Nullable`)
- **SPI annotations:** `@IsSPIInterface` on SPI interfaces, `@IsSPIImplementation` on implementations
- **Formatting:** Space before parentheses in method calls/declarations: `foo ()`, `new Bar ()`, `if (x)`. Space inside generics: `ICommonsList <String>`.
- **Settings/builder pattern:** Mutable class with chainable setters returning `this` (see `ScubaUploaderSettings` or `HttpRetrySettings` in phase4 for reference). Include `assignFrom()`, `getClone()`, `equals()`, `hashCode()`, `toString()`.
- **All classes** must have Javadoc with `@author Philip Helger`.
- **License header:** Apache 2.0, copyright 2026.

## Architecture

ph-scuba is a multi-module Maven project for uploading artifacts to ph-diver repositories.

**Dependency flow:** `ph-scuba-api` <- `ph-scuba-core` <- `ph-scuba-phive` <- `ph-scuba-cli`

### ph-scuba-bom
Bill of Materials listing all ph-scuba library artifacts with `${project.version}`. Consumers import it instead of `ph-scuba-parent-pom`. When adding a new library module, add it to this BOM as well. `ph-scuba-cli` is an application and deliberately not part of the BOM.

### ph-scuba-api
Pure interfaces and exceptions. Defines `IScubaUploader` (upload contract), `IUploadContentValidatorSPI` (Java ServiceLoader interface for file-extension-based content validation), `IUploadContentValidatorRegistry` (dispatch interface with context path support for recursive validation) and `IUploadContainerContext` (access to the other entries of the ZIP archive of a validated entry; passed via the default `isValidContent`/`validateContent` overloads with a container parameter). `CScubaVersion` provides the version and build timestamp from the Maven-filtered `ph-scuba-version.properties` (used by the CLI for `--version`).

### ph-scuba-core
Upload pipeline implementation. `ScubaUploader` delegates content validation to `UploadContentValidator`, which loads all `IUploadContentValidatorSPI` implementations via ServiceLoader and dispatches by file extension. Built-in validators: `.xsd`, `.sch`, `.xslt`/`.xsl`, `.zip`. The `.xsd` validator overrides the ph-commons parser defaults to allow a DOCTYPE with an internal subset (needed for the UBL 2.1 xmldsig XSD), matching phive's `XMLSchemaCache.createXSDSchemaFactory`; external DTDs/entities stay disabled - keep both in sync. Optionally (`ScubaUploaderSettings.setCompileXsd`, default off, CLI `--compile-xsd`) the `.xsd` validator compiles the XSD with a JDK `SchemaFactory`: system IDs use the pseudo scheme `scuba-upload:/` (the only allowed `ACCESS_EXTERNAL_SCHEMA`; Java cannot open it, so nothing is loaded by URL), and its `LSResourceResolver` resolves references only against the `IUploadContainerContext` (same (nested) ZIP archive, never leaving its root); every unresolvable reference is an error. The `.sch` and `.xslt` validators keep the default (no DOCTYPE). The `.sch` validator checks the structure via `PSSchema.isValid`, but cannot resolve `sch:include` (only the single file is available); with schema-level includes it ignores only the "no patterns or groups" error and warns. File extensions are matched case-insensitively (SPI validators register lower case extensions). The ZIP validator walks the archive with `ZipWalker` from ph-commons `ph-io` (`com.helger.io.zip`, since ph-commons 12.7.2), which checks the ZIP header, descends into nested ZIPs itself and enforces the `ZipWalkerSettings` limits (per instance via `ScubaUploaderSettings.setZipWalkerSettings`, otherwise the global `ZipContentValidator.setSettings`); it skips the folder `__MACOSX/` in the root of each (nested) archive unless `setSkipZipMacOsFolder (false)`; it buffers the ZIP and passes each entry an `IUploadContainerContext`, whose entries are read lazily by a second walk; entries are validated via `IUploadContentValidatorRegistry` with the context path `zip:<path>`, nested paths separated by `/`. phive's `DefaultVESLoaderXSD` uses the same walker. The content check related settings reach the SPI instances via the constructor `UploadContentValidator (IRepoStorageWithToc, ScubaUploaderSettings)` (each instance loads its own validators, so the settings are per uploader). `ScubaUploader` reads a payload once into memory, so that the checked content is the uploaded content; callers of `validateContent` close the stream.

SPI registration: `src/main/resources/META-INF/services/com.helger.scuba.api.spi.IUploadContentValidatorSPI`

### ph-scuba-phive
Optional phive-specific module. Provides SPI validators for `.ves` and `.status` files (require phive dependencies) and `PhiveUploader` for VES lifecycle management (addVES, addVESStatus, setVESDeprecated, setVESNotDeprecated, setVESValidityDate). `VesContentValidatorSPI` loads the VES eagerly against the target repository; an optional `IVESRequirementResolver` (phive 12.4.0+, `setRequirementResolver`, shortcut `PhiveUploader.setRequirementResolver`, which finds the SPI instance via `UploadContentValidator.getValidatorOfClass`) resolves requirements that are not in the repository. Default none; the CLI keeps the default. `SPDXHelper` validates SPDX IDs/names and lists all licenses (`getAllSpdxEntries`, `SpdxEntry`, sorted case-insensitively by ID) from `external/codelists/spdx.xml`. Separated to avoid pulling phive dependencies when not needed. `PhiveUploader` has a configurable history author (`setAuthor`) and an opt-in `setFailOnStatusHashMismatch` (off by default, not enabled by the CLI; when on, a hash state other than `VERIFIED_MATCHING` is refused); status modifications require the `.ves` to exist, are checked by the `.status` validator before writing and throw `IllegalStateException` on failure.

### ph-scuba-cli
picocli based command line client (`com.helger.scuba.cli.ScubaCli`), packaged as shaded JAR and Docker image `phelger/scuba` (`ph-scuba-cli/Dockerfile`, `docker/build-all.sh [version]` - bump the default `version` there on release; the Dockerfile downloads the shaded JAR of the build argument `VERSION` from the GitHub release, never from `target/`, so that no local files end up in the image) The image build has a training run for the JDK 25 AOT cache (`-XX:AOTCacheOutput`, used via `-XX:AOTCache` in the `ENTRYPOINT`; its JVM options must stay identical to those of the `ENTRYPOINT`), with `ph-scuba-cli/src/test/resources/external/valid.xsd` downloaded from the release tag on GitHub - moving or renaming them breaks the image build.. Repository selection via `--basedir` (localfs, must exist) or `--config` + `--repo` (ph-diver-repo-config; types `localfs`, `http`, `aws-s3` - the factories are registered in `CliRepoOptions.createFactoryRegistry`). `CliRepoOptions.createRepoStorage` returns a `ConfiguredRepoStorage` that each command closes via try-with-resources. `ScubaCli` holds the ph-config `IConfig` (default `ConfigFactory.getDefaultConfig ()` in `main`) that the HTTP factory uses to resolve `password-key` / `bearertoken-key`; tests pass their own via `CliRunner.runWithConfig`. Commands: `upload`, `validate`, `exists`, `versions`, `ves add|add-status|deprecate|undeprecate|validity|latest|latest-release|latest-active`, `generate-completion` (picocli `AutoComplete`). `upload`, `ves add` and `ves add-status` support `--dry-run`. `upload` and `validate` share the mixin `CliCheckOptions` (`--zip-max-entries`, `--zip-max-size`, `--zip-max-depth`, `--compile-xsd`), which fills `ScubaUploaderSettings`. Each command prints the headline `ScubaCli.getHeadline ()` (product name and version) as info message via `CliLogOptions.createLogHandler`, so `-q` suppresses it; `createCommandLine` also sets it as usage header heading of all (sub) commands (not `header`, which picocli would show instead of the description in the command list). The headline is a method on purpose: reading `CScubaVersion` creates a logger, which must not happen during class initialisation of `ScubaCli`, before `main` set the log level. `simplelogger.properties` pins the HttpClient header/wire loggers to `info`, so that credentials are never logged. Exit codes are defined in `ScubaCli` (0 ok, 1 failure, 2 usage, 3 technical error, 4 conflict). Verbose mode: `ScubaCli.main` scans the arguments for `-v` (`isVerboseRequested`) and sets the slf4j-simple level to `info` before any logger exists - this cannot be tested in-process, check it with the shaded JAR; the exception handler prints stack traces when the failing command matched `--verbose`. Tests run the client in-process via `CliRunner`. Dependencies are one-way: ph-scuba -> phive -> ph-diver; never add a dependency from ph-diver or phive back to ph-scuba. Documented on the wiki page `Command-Line-Client.md`.

### Key external dependencies
- **ph-diver** (`com.helger.diver`): DVR coordinates, repository storage abstraction (`IRepoStorageWithToc`)
- **phive** (`com.helger.phive`): VES/VESStatus model and engine (only in ph-scuba-phive)
- **ph-commons** (`com.helger.commons`): Base utilities, error handling (`ErrorList`, `SingleError`), XML processing

## Wiki

The design and user documentation lives in the separate GitHub wiki repository, checked out at `../ph-scuba.wiki` (https://github.com/phax/ph-scuba/wiki). Update it when making material changes to module structure, architecture or the command line client, and keep `Home.md` and `_Sidebar.md` in sync with the pages. Use Gollum links: `[[Page Name]]` or `[[display text|Page Name]]`, and `[text](Page-Name#anchor)` for anchors - not `[text](Page.md)`.
