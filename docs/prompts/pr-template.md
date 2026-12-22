# PR description template

Claude Code fills this in for every milestone PR. Keep it short and concrete; Burak reads it on his phone.

```markdown
## MNN: <title>

**What you can try:** one or two sentences in plain words.

### Before you test
- Setup needed: <none | section X of docs/setup/before-you-start.md: what exactly>
- Blocked until setup: <none | which features and why>

### Phone test script
1. Install the APK from the bot comment below (it updates the previous one).
2. <step: what to tap, what you should see>
3. ...
(S7 Edge specific checks marked "S7".)

### Done
- <scope item> ✅
- <scope item> ✅ (deviation: see decisions.md D-xx)

### Not done / known limits
- <item, why, where it goes next>

### Screenshots
Changed screenshots are in the CI comment. Key ones: <list of screenshot file names>.

### Backend
- Migrations: <files> (applied to flove-dev by CI)
- Edge functions: <names>
- New feed event types: <types, and whether they push>

### Checks
- [ ] `./gradlew affectedCheck` passed locally, and CI's full run (`ciCheck`, no `tests-only` label) is green
- [ ] `supabase test db` passed (or: run in CI only, Docker unavailable)
- [ ] Screenshots reviewed: modern-en, small-de (and small-en-fs130 where listed)
- [ ] Strings in EN and DE
- [ ] PROGRESS.md and decisions.md updated
```
