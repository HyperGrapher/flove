# M03: Sign-in

**Goal:** people can create an account and sign in with email + password (verified by a 6-digit email code) or with Google, reset their password, and sign out. Sessions survive restarts.

**Depends on:** M02. **Branch:** `m03-auth`.

**Read first:** `docs/design/04-screens.md` §2 (Welcome, Email), mockup `01-welcome.html`, `01-architecture.md` §5, supabase-kt Auth docs (email OTP, `signInWith(IDToken)`), Android Credential Manager docs (`GetGoogleIdOption` / `GetSignInWithGoogleOption`).

## Scope

**In:** `feature/auth` module: Welcome, SignUp, SignIn, VerifyCode, ForgotPassword, NewPassword screens; Google sign-in via Credential Manager + `googleid` library → Supabase `signInWith(IDToken)` with a nonce; session persistence; sign-out (temporary button on the placeholder Home menu until Settings exists); routing after sign-in to a temporary "Onboarding comes next" screen.

**Out:** onboarding (M04), profile editing (M16), account deletion (M16), magic links (we use codes, not links).

## Backend

- No schema change. Check `profiles` trigger fills `display_name` from Google metadata (`full_name`/`name`) and avatar URL is ignored (we use our own uploads).
- pgTAP: profile created for a user with Google-like metadata and for email sign-up.
- Hosted settings are done by Burak (setup section D): email templates use `{{ .Token }}` (codes, not links), Google provider enabled with the Web client id, "Skip nonce check" **off**.

## Android

1. **Welcome**: as the mockup: hero art (`home-hero-bg` from `art/source` → WebP in `core/designsystem` drawables), icon with glow, wordmark, 3-slide copy pager, Google (`Light`) and email (`Tonal`) buttons, terms line (links later in M22; plain text now).
2. **Email sign-up**: email + password (min 8; show strength hint, not a meter) → `auth.signUpWith(Email)` → VerifyCode. Use `OtpField`; `auth.verifyEmailOtp(type = SIGNUP, email, token)`; resend after 45 s (`auth.resendEmail`). Rate-limit message from server errors.
3. **Email sign-in**: `signInWith(Email)`; "Email not confirmed" → VerifyCode (resend first).
4. **Forgot password**: `resetPasswordForEmail(email)` → VerifyCode with type RECOVERY → NewPassword (`updateUser { password }`) → signed in.
5. **Google**: `CredentialManager.getCredential` with `GetSignInWithGoogleOption(serverClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID)` (button flow) and a SHA-256 hashed nonce; on success `auth.signInWith(IDToken) { idToken; provider = Google; nonce = rawNonce }`. Handle cancel (no error), no Google account, and missing client id (button disabled with a note in debug builds).
6. **Session**: supabase-kt auto-refresh, session stored in its Android storage; `SessionRepository` drives navigation. On sign-out clear Room and DataStore user data.
7. Keyboard: `imePadding`, IME actions (Next, Done), autofill hints (`ContentType.EmailAddress`, `Password`, `NewPassword`) so password managers work.
8. Errors → strings: invalid credentials (same text for unknown email), weak password, email in use (offer sign-in), code wrong/expired, too many requests, network.

## Strings

All auth texts in EN/DE (du-form in German: "Melde dich an", "Konto erstellen", "Wir haben dir einen Code geschickt").

## Tests

- Unit: each ViewModel (validation, loading, error mapping, navigation effects) with a fake auth data source; nonce generation and hashing.
- Compose UI: sign-up form validation; OTP paste and submit.
- Screenshot: Welcome (modern-en, small-de, small-en-fs130), SignIn, SignUp, VerifyCode, ForgotPassword, NewPassword, error states (modern-en, small-de).

## Acceptance criteria

- New email account → code arrives → verified → lands on the temporary onboarding screen; restart keeps the session.
- Google sign-in works on both phones with the release-signed dev APK.
- Sign-out returns to Welcome without the pager auto-playing.

## Phone test script

1. Welcome screen: hero art, icon, three swipeable lines, two buttons fixed at the bottom (S7 Edge: nothing overlaps).
2. "Continue with email" → create an account with a real email → enter the 6-digit code from the mail → "Onboarding comes next".
3. Close and reopen the app: still signed in. Sign out (menu on the placeholder) → back to Welcome.
4. Sign in again with the wrong password → friendly error; then the right one.
5. "Forgot password?" → code → new password → signed in.
6. Girlfriend: "Continue with Google" → pick the account → signed in. (If Google fails, check setup D: SHA-1 of the release key in the Android OAuth client.)
7. Both phones in German: all auth screens are German.

## Setup by Burak

Section D of `docs/setup/before-you-start.md` (Google Cloud OAuth clients, Supabase auth settings and email templates, `GOOGLE_WEB_CLIENT_ID` secret).
