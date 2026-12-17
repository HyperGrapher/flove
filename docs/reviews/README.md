# Code reviews

Each review is one file here, with a ready-to-paste fix prompt in `docs/prompts/`.

## Naming

- Review: `docs/reviews/review-<range>-<YYYY-MM-DD>.md`, for example `review-M00-M06-2026-12-17.md`.
- Fix prompt: `docs/prompts/fix-review-<range>-<YYYY-MM-DD>.md`, with the same range and date as its review.
- `<range>` is the milestones the review covers (`M00-M06`), or one milestone (`M07`).
- A second review with the same range on the same day gets `-2`, then `-3`, at the end of both names (`review-M00-M06-2026-12-17-2.md`).
- The fix branch and its PR title use the same name: branch `fix-review-<range>-<YYYY-MM-DD>`, title `Fix: review <range> <YYYY-MM-DD>`.
