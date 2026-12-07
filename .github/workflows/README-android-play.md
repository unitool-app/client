# Android → Google Play (GitHub Actions)

`android-play.yml` builds the Android app on an Ubuntu runner, signs it with the upload key and
publishes the bundle to Google Play. It runs on every push to `main`/`master` and can be started
by hand (**Actions → Build and Deploy Android to Google Play → Run workflow**), which offers two
inputs: `upload` — turn it off for a build that only leaves an artifact behind — and `track`.

There is no Fastlane. Unlike iOS, nothing on the Android path needs a keychain, a provisioning
profile or Xcode, so Gradle plus one upload action is the whole conveyor.

The repository is `unitool-app/client`; the Play package is `cx.m42.unitool`. The two are unrelated
strings and neither can be inferred from the other — the package is fixed the moment the Play app
record is created and can never be changed for that listing afterwards.

## What a run does

1. Checks that all six secrets exist, before spending forty minutes finding out one does not, and
   writes `composeApp/google-services.json` out of one of them. That file is gitignored and so
   absent from the checkout; without it the build applies no Firebase plugin and silently produces
   an app that can never receive a push.
2. Writes the upload keystore into `RUNNER_TEMP` — never into the workspace, where the artifact
   upload at the end would sweep it up — and confirms with `keytool` that it holds the alias the
   build is about to ask for.
3. Builds everything with `SUPERIZER_FROM_MAVEN=1`: the library is the release the catalogue
   pins, out of Superizer's GitHub Packages, not a checkout compiled again. See [The library](#the-library) below; this is the step that differs
   most from a single-repository app.
4. Runs **no tests and no listing check** (owner, 2026-10-11): a push to `main` goes straight to
   internal testing. `scripts/verify.sh` and `python3 play/check-listing.py` are run by hand, and
   `verify.yml` runs the first in CI on demand (`gh workflow run verify.yml --ref main`).
5. Builds `:composeApp:bundleRelease` (the `.aab` Play takes) and `:composeApp:assembleGithub`
   (an `.apk`, because a bundle cannot be sideloaded and RELEASING.md §2 wants the release build
   on a real device). The `github` build type is `release` plus Superizer's self-update
   (`composeApp/src/androidGithub`) — the Play bundle has neither its code nor
   `REQUEST_INSTALL_PACKAGES`. Kept as run artifacts for 90 days, with `mapping.txt`.
6. Verifies the APK is signed by one key, is `cx.m42.unitool` at this versionCode, carries the
   permission and both `cx.m42.superizer.updates.*` receivers, and writes `update.json` out of it
   (versionCode, versionName, sha256, size, signer, minSdk); fails if the Play manifest has the
   permission; checks the bundle carries its `proguard.map`.
6a. **On every push to `main`** (and a manual run with `upload`): publishes the APK and
   `update.json` as the GitHub release `android-<versionCode>`. Installed APKs from there check the
   releases every 6 hours and offer «Вышла сборка N» (Settings → «Обновления»). A phone with the
   Play install cannot take this APK over it — Play re-signs with its own key — and has to
   uninstall once. The upload key is the signing key of this channel: resetting it in Play Console
   means everyone on the GitHub channel reinstalls once.
7. Uploads the bundle with `r0adkll/upload-google-play`.
8. **Asks Play where the build actually landed** (`scripts/play-track-check.py`) and fails if the
   versionCode is not on the intended track. The upload action reports what it *sent*; this
   reports what Play *has*. Those came apart once already — a release went to `internal`, a track
   with nobody on it, through a run where every step was green — and nothing in the run said so.

## The library

Superizer is a dependency, not a subproject, and `settings.gradle.kts` resolves it one of two ways:
a checkout at `../superizer` becomes a composite build, and anything else falls back to Maven
coordinates. RELEASING.md is explicit that a release must not be built the first way — a composite
substitutes whatever is in that directory regardless of what `gradle/libs.versions.toml` pins, so
the shipped binary would contain a version of the library that no number describes.

So the workflow does the second: every workflow sets `SUPERIZER_FROM_MAVEN=1` and resolves the
library as a built release, at exactly the version the catalogue names, from Superizer's GitHub
Packages (`maven.pkg.github.com/adminization/superizer`, filled by its own `publish.yml` on every
push to its `master`). That is mode C of 12 §2. Nothing of the library is checked out or compiled
here any more — not on Linux, and not on the Mac, where only the framework is linked.

GitHub Packages asks for a token even to read a public package. The job's own `GITHUB_TOKEN` is
enough — every workflow has `permissions: packages: read`, and the package is public (restoapp's
CI proved it on 2026-11-17, run 44004546978). No secret is set. `SUPERIZER_PACKAGES_TOKEN`, a
classic PAT with `read:packages`, takes precedence if it ever is — for the day Superizer is private.

Locally nothing changes: with `../superizer` next door it is a composite build, as before. To build
the way CI does, run with `SUPERIZER_FROM_MAVEN=1` and put `SuperizerPackagesUsername` and
`SuperizerPackagesPassword` in `~/.gradle/gradle.properties` (or have the version in mavenLocal).

### The ordering this creates

A change that spans both repositories has one legal order:

1. Push Superizer to `master`, and wait for its `publish` run to release the new version.
2. Raise `superizer` in `gradle/libs.versions.toml` to that version, then push Unitool.

Push them the other way round and dependency resolution fails: the version is not in Packages yet.
That failure is loud and names the version, which is the point — CI no longer builds against
whatever the library's default branch holds at the moment the job starts.

## Every build goes to internal testing

Push to `main`, and the bundle is published to the `internal` track — the console's «Внутреннее
тестирование» (owner, 2026-10-12). It reaches its testers within minutes and is not reviewed. The
track is fixed in the workflow, and step 8 above fails the run if the release is anywhere else. A
manual run can pick another track for a one-off; a push never does.

## Which track a build lands on

Play names its tracks in the API, and the name is **not** the label the console shows. The four
built-in ids are `internal` (internal testing), `alpha` (closed testing), `beta` (open testing) and
`production`.

Only the testers of the track a build lands on can install it. So the `internal` track needs its
own tester list — Play Console → Testing → Internal testing → *Testers* — and it is a different
list from closed testing's: the testers already on `alpha` do not see an `internal` build.
Publishing to a track nobody is on is the failure that looks most like success — green run,
uploaded bundle, nobody able to install it. Promote to closed testing or production from the
console once the release build has been through the device smoke test in RELEASING.md §2.

The `PLAY_TRACK` repository variable used to choose the track and still says `alpha`; the workflow
no longer reads it, because it would beat the `internal` default. Delete it or leave it — it is
inert. An id no track has fails the upload with `Track not found` and nothing else — the error does
not list the tracks that do exist, so read the id off the Play Developer API (`edits.tracks.list`)
rather than off the console's heading.

Anything past internal testing wants two more things:

* **A tester list** — Play Console → Testing → the track → *Testers*. Without one the release is
  created and visible in the console, and nobody can install it.
* **The content forms filled in** — privacy policy, data safety, content rating, target audience,
  ads. RELEASING.md §4 has Unitool's answer to each. The upload still succeeds without them; the
  release simply stays undistributed, with the reason under the app's *Dashboard*.

## Required repository secrets

| Secret | What it is |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 .secrets/upload-keystore.jks` — the upload key |
| `ANDROID_KEYSTORE_PASSWORD` | Its store password |
| `ANDROID_KEY_ALIAS` | Alias inside the keystore (`upload`) |
| `ANDROID_KEY_PASSWORD` | Password of that key; equal to the store password for a PKCS12 keystore |
| `PLAY_SERVICE_ACCOUNT_JSON` | The whole service-account JSON, pasted as-is, of an account with Play Developer API access |
| `GOOGLE_SERVICES_JSON_BASE64` | `base64 -w0 composeApp/google-services.json` — the Firebase Android config for project `unitool-b1529`. Per-deployment, gitignored, and the difference between a build that receives notifications and one that cannot |

The first four come from `.secrets/`, and one script puts them there:

```bash
./scripts/push-play-secrets.sh unitool-app/client
```

It checks that the keystore opens with that password and holds that alias before it sets anything,
and it uses `printf` rather than `echo` — a trailing newline breaks a base64 blob once it is in the
runner, and the only symptom is a keystore Java will not open.

The last two are not derivable from anything in the repository. `GOOGLE_SERVICES_JSON_BASE64` is
downloaded from the Firebase console for package `cx.m42.unitool`; the workflow refuses a config
whose client list does not contain that package, because the alternative is a green build that
receives nothing.

`PLAY_SERVICE_ACCOUNT_JSON` is the awkward one. It is a file somebody
downloads once from Google Cloud, and the script prints the steps and exits 1 when it is missing —
after setting the other four, because the signing key exists on exactly one machine and waiting for
a web form before copying it off is the wrong order. Save it as `.secrets/play-service-account.json`
and run the script again; setting the first four a second time costs nothing.

> **It is not the Firebase service account.** The key in the reference app's
> `data/Agentiz-push-config/firebase-service-account.json` signs FCM messages and cannot reach the
> Play Developer API at all — asked for `cx.m42.agentiz`, Google answers *"Google Play Android
> Developer API has not been used in project 12377090594 before or it is disabled"*. The two are
> different accounts with different grants, and the reference app's real Play credential exists
> only as a GitHub secret, which GitHub will not read back to anybody.

## Version numbers

* **versionCode** — `1000 + github.run_number`, read by `composeApp/build.gradle.kts` from
  `ANDROID_VERSION_CODE`. Play refuses a code it has already accepted, and a run number only ever
  grows within a repository, so re-running an old commit cannot collide with another CI upload.
  The offset reserves everything below 1000 for bundles built by hand, which is not hypothetical:
  the first release has to be uploaded that way. A local build with the variable unset keeps `1`.
* **versionName** — `appVersionName` in `composeApp/build.gradle.kts` (`1.0`). Play shows it to
  testers and does not care whether it repeats.
* **release name** — the bare `github.run_number`, which is what Play Console lists the release
  under. Only ever read by a person, so it is the one number that opens the run that built it; the
  run knows its own commit, which is why no SHA is carried. It tracks the versionCode by
  construction — release `4` is versionCode `1004`.
* **What's new** — `play/whatsnew/`, edited by a person before a release, one file per locale with
  no extension. A locale does **not** have to exist in the store listing: this app's listing is
  `en-US` only and its `ru-RU` notes publish fine. See `play/WHATSNEW.md`.

## Before the first run

Three things have to exist, and none of them can be created from CI. Two of them already do — the
Play Developer API was asked, rather than the console being read over somebody's shoulder:

1. **The app record in Play Console**, package `cx.m42.unitool`. ✅ It exists. The package was
   fixed when the record was created and can never be changed for that listing.
2. **A service account with Play Developer API access.** ✅
   `fastlane-play-uploader@alpine-scholar-468911-g6.iam.gserviceaccount.com`, which also publishes
   the reference app, and which `edits.tracks.list` confirms can reach `cx.m42.unitool`. Note that
   the account is granted per app in Play Console → Users and permissions: a new app is invisible
   to it until somebody adds it there, and the grant takes a few minutes to propagate. A run
   started straight after it can fail with `The caller does not have permission` and then succeed
   on a re-run with nothing changed.
3. **One release uploaded by hand.** ✅ Done, before any of this existed: release `1 (1.0)`,
   versionCode `1`, on the `alpha` track. Google does not let the API create an app's *first*
   release, and that upload is also what registered the upload key with Play App Signing — which
   is why the certificate in `ANDROID_KEYSTORE_BASE64` is the one Play expects. Nothing here has
   to be done by hand again.

All three hold, so a run can publish end to end.

> This section briefly said the opposite, on the strength of a script that read `track` where the
> API returns `tracks` and therefore found an empty list every time. Read the raw response before
> believing a summary of it — including this one.

## The upload key

`cx.m42.unitool` uses **Play App Signing**: Play holds the key that actually signs what users
install, and the key in these secrets is only the *upload* key — the credential that proves a
bundle comes from us. Losing it is recoverable, at the cost of a support round-trip; losing an app
signing key would not be, which is why Play holds it.

It lives at `.secrets/upload-keystore.jks`, is not in the repository and is not in Play. **Back it
up somewhere other than this machine.** RELEASING.md has the `keytool` line that generated it and
the one that generates a replacement.

## Building a signed binary by hand

The signing values come from the environment, or from `composeApp/keystore.properties` when there
is no environment to speak of. With neither, `release` builds **unsigned** and still succeeds — a
clone must not need a keystore to compile.

```bash
SUPERIZER_FROM_MAVEN=1 ./gradlew :composeApp:bundleRelease
```
