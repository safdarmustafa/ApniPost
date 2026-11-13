# ApniPost EN/HI Language — Production Plan

## Audit of `SKILL.md` vs this app

| Skill item | ApniPost reality | Verdict |
|---|---|---|
| AppCompat + `setApplicationLocales` | `MainActivity` is `ComponentActivity`; no appcompat dep | **Must add** |
| Cream overlay | App UI is **white**, splash is **brand blue** | Use **white** cover (`#FFFFFF`), never black/cream |
| Login language control | `LanguageChip` exists but **disabled** on Login/OTP | Wire production `LoginLanguageButton` |
| Profile sheet | Natural fit in Account section | Add Language row + sheet |
| `values` / `values-hi` | Only mixed `values/strings.xml` | Split: `values` = EN, `values-hi` = HI |
| Migrate all hardcoded UI | Heavy Hindi in SubscriptionScreen / CategoryLabels / VM toasts | **Phase 2** — do not rewrite payment logic |
| Unit tests | Required | Ship with infra |

## Safety rules (non-negotiable)

1. Do **not** change Cashfree / `SubscriptionViewModel` payment state machines.
2. Do **not** `Activity.recreate()` or wrap `LocalContext` with `createConfigurationContext`.
3. Do **not** store language in session/DataStore (logout-safe via AppCompat locales).
4. Language change mid-checkout: UI only; payment IDs untouched.
5. Keep `rememberLauncherForActivityResult` on Activity context.

## Phases

### Phase 1 (this PR) — infrastructure + switch UX

- appcompat, `locales_config`, manifest `configChanges` + `localeConfig`
- `AppLanguage`, overlay helpers, `LocalizedContext`, `localizedLabel`
- `LanguageChangeFade` in `MainActivity` (`AppCompatActivity`)
- Login/OTP: `LoginLanguageButton`
- Profile: Language row + `LanguagePickerSheet`
- `values` (EN) + `values-hi` (HI) for all existing string keys + language keys
- Unit tests under `i18n/` — must pass

### Phase 2 (done on `lang/feature` — no payment logic changes)

- `SubscriptionScreen` hardcoded Hindi → `stringResource`
- `CategoryLabels` → localized `R.string.category_*` via `stringResource`
- `SubscriptionViewModel` MSG_* → `@StringRes` in UiState; UI resolves with `stringResource` / `getString`
- Ringtones "All" chip + `hindi_name` → `localizedLabel` / `category_all`
- AppNavHost checkout fail uses analytics key only; user copy from resources

## Acceptance

- [ ] EN↔HI on login + profile, no black flash
- [ ] Logout keeps language
- [ ] Gallery / Cashfree callbacks still work
- [ ] `./gradlew :app:testDebugUnitTest --tests "*.i18n.*"` green
