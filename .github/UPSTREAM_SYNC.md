# Syncing upstream releases into the fork

This fork (`jloutsch/GraceLauncher`) tracks `Galaxy-rio/GraceLauncher`. When upstream publishes a release,
`.github/workflows/upstream-sync.yml` merges the release tag into a `sync-<tag>` branch, asks Claude to reconcile it
using the rules below, builds and tests it, and opens a pull request. Nothing reaches `master` until the PR is merged
by a person.

These rules are also what a person, or Claude in an interactive session, should follow when syncing by hand.

## The goal

Take the upstream release as a whole, and keep the fork's own features working on top of it. **Where upstream now
ships a feature the fork built on its own, upstream's version wins**: adopt upstream's data model, settings and UI,
then re-apply only the fork's behaviour that upstream lacks, on top of upstream's version. Delete the fork's duplicate
rather than keeping two ways to do the same thing.

## Rules

1. **Upstream first.** When a conflict is between upstream's change and fork code that does the same job, take
   upstream's side and port the fork's extra behaviour onto it. When upstream and the fork changed unrelated things in
   the same lines, keep both.
2. **Superseding a fork feature.** Find fork features by the `Fork:` comments in the code (`git grep -n "Fork:"`) and
   by `data/ForkSettingsJson.kt`. For each one, check whether this release adds the same capability (read the release
   notes and `git diff <previous-tag> <new-tag>`). If it does:
   - remove the fork's implementation, its settings, strings and tests;
   - keep the fork's behaviour that upstream lacks, re-implemented on upstream's version, marked with a `Fork:`
     comment that says what it adds;
   - convert users' existing fork data once (see rule 4), so nothing they set up is lost.
3. **Database.** The fork's Room schema mirrors upstream's exactly. Take upstream's `LauncherDatabase`, migrations and
   `app/schemas/**` as they are. Never add a column, table or version of the fork's own: fork-only settings live as
   extra fields inside upstream's JSON columns (`data/ForkSettingsJson.kt`). Commit the schema JSON Room generates.
4. **Data conversion.** When a fork feature moves onto upstream's storage, convert the old fork data once, the first
   time the app reads it, and then clear the old fork field so the conversion doesn't run again (example:
   `migrateForkWidgetStacks` in `LauncherSettingsRepository`). Add an androidTest for the conversion. Backups from older
   fork builds don't need to stay importable.
5. **Strings.** Take upstream's `res/values*/strings.xml`. Keep fork strings only while a fork feature still uses
   them; remove the ones a superseded feature used. Don't edit translations by hand.
6. **Settings search.** The fork's settings search index (`ui/settings/SettingsSearchIndex.kt`) must cover every
   settings row. When upstream adds pages or rows, index them, or list them in `notSearchable` in
   `SettingsSearchIndexTest` when they only appear after choosing an item. Add `SettingsSearchScroll(<listState>)` to
   new settings LazyColumns.
7. **Tests.** Keep the fork's tests for fork behaviour that survives. Update or delete the tests of anything removed.
   Never skip, disable or weaken a test to get the build green.
8. **Stay in scope.** Don't refactor, rename or "improve" code the sync doesn't need to touch.

## Checks before the PR

- `bash ./gradlew :app:testDebugUnitTest` passes (`gradlew` has no execute bit in this repo).
- `bash ./gradlew :app:compileDebugAndroidTestKotlin :app:assembleDebug` succeeds.
- No conflict markers remain (`git diff --check`, `git grep -nE '^(<<<<<<<|>>>>>>>)'`).
- Instrumented tests (`connectedDebugAndroidTest`) need a phone or emulator, so they are run by hand after the PR.

## The PR description

List, so the reviewer can check each one on the phone:
- **Superseded:** each fork feature replaced by upstream's, what of the fork's behaviour was kept, and how old data is
  converted.
- **Dropped:** fork behaviour that no longer exists, and why.
- **Conflicts:** each conflict and which way it was resolved.
- **Checks:** what passed, what failed, and what wasn't run.

## Contributing back upstream

The upstream maintainer wants contributions credited to the fork's owner only: no Claude author or co-author
trailers in commits or PRs sent to `Galaxy-rio/GraceLauncher`. This applies to upstream PRs, not to the fork's own
sync PRs.
