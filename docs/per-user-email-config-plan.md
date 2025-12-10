# Per-user email delivery configuration: implementation plan

## Current state
- The v2 email implementation already stores provider and recipient rows with a `user_id`, and exposes CRUD controllers under `/api/v2/email/providers` and `/api/v2/email/recipients` that rely on the authenticated user. Providers can also be marked as `shared` so non-admin users see admin-provided entries alongside their own.【F:booklore-api/src/main/java/com/adityachandel/booklore/service/email/EmailProviderV2Service.java†L31-L142】【F:booklore-api/src/main/java/com/adityachandel/booklore/service/email/EmailRecipientV2Service.java†L29-L94】
- Sending a book pulls the provider/recipient by the caller’s user ID (allowing shared providers) and uses the caller’s defaults for the quick-send path. Authorization errors are thrown when a user references an inaccessible provider or recipient.【F:booklore-api/src/main/java/com/adityachandel/booklore/service/email/SendEmailV2Service.java†L46-L188】
- The database schema already defines `email_provider_v2` and `email_recipient_v2` tables keyed by `user_id`, with uniqueness scoped per user.【F:booklore-api/src/main/resources/db/migration/V57__Create_Email_V2_Tables.sql†L1-L33】
- The Angular settings area exposes “Email v2” screens for providers and recipients, and the book sender dialog populates dropdowns from those endpoints.【F:booklore-ui/src/app/features/settings/email-v2/email-v2-provider/email-v2-provider.component.ts†L31-L185】【F:booklore-ui/src/app/features/book/components/book-sender/book-sender.component.ts†L23-L112】

## Proposed scope and objectives
- Treat email delivery configuration as strictly per-user by default. Users manage their own providers and recipients and can only send with their own data.
- Keep an optional admin-controlled “shared provider” feature to ease single-user and centrally-managed setups, but make sharing explicit and auditable.
- Provide a smooth migration from any legacy global email configuration to the new per-user model, defaulting ownership to the first admin (or a chosen user) while preventing cross-user visibility.

## Backend plan
1. **Data model hardening**
   - Enforce user-scoped uniqueness on provider names/emails at the JPA level (class-level `@Table(uniqueConstraints=...)` instead of column-level `unique=true`) to match the schema and prevent global uniqueness collisions.
   - Ensure all repository methods filter by `user_id` or shared/admin visibility; add derived queries like `existsByIdAndUserId` where missing to simplify authorization checks.
   - Add a guard that shared providers are only created/updated by admins and never expose passwords to non-owners in DTOs/logs.

2. **Entity/DTO adjustments**
   - Extend `EmailProviderV2Entity`/DTO to distinguish provider `type` (SMTP vs API) if needed, and to carry metadata for UX (e.g., display name, last-updated). Keep secrets write-only in requests and omit from list/detail responses for non-owners.
   - Add optional `ownerDisplayName` to DTOs for shared providers so consumers can show “Shared by admin”.

3. **Services and authorization**
   - Centralize access checks in the services: providers/recipients must belong to the current user or (for providers) be shared by an admin. Replace any global counts (e.g., `repository.count()`) with user-scoped counts to avoid cross-user side effects.
   - Update deletion/selection logic to avoid reassigning defaults across users (currently iterates all preferences/recipients). Keep default selection strictly within the current user’s set; if a default is removed and no other item exists, clear the preference instead of picking a random other user’s row.
   - Consider an “instance default” bootstrap path: on first login for the first admin, clone legacy global config into their personal set and mark a default.

4. **Controllers and API surface**
   - Keep existing REST shapes but clarify semantics: endpoints operate on the authenticated user’s resources. Add 404 for any attempt to reference non-owned/non-shared IDs.
   - Optionally add `/api/v2/email/providers/shared` (admin only) to list what is shared, and `/me` flavored endpoints in the future for clarity.
   - Validate request payloads to prevent toggling `shared` or `default` flags by non-admins.

5. **Migrations**
   - Create a Flyway migration to move legacy global config into per-user tables:
     - Detect existing rows in legacy `email_provider`/`email_recipient` tables (or v2 tables missing `user_id`).
     - Choose the target owner: prefer the earliest admin user; fallback to user with ID 1.
     - Insert providers/recipients under that user with `is_default` mapped to a user preference row; mark providers as `shared=true` if the instance previously exposed them globally.
     - Backfill `user_email_provider_preference` per migrated user and null out global defaults.
   - Add a reversible backup step (copy legacy rows to `_backup` tables) for safety.

6. **Email sending flow**
   - Ensure `SendEmailV2Service` only uses providers/recipients validated for the caller; reject shared provider passwords being logged. Add rate limiting hooks or audit logs per user for send attempts.
   - Update quick-send to fail gracefully when a user lacks a default provider/recipient and return actionable error codes/messages.

## Frontend plan
1. **Settings UI**
   - Add an “Email & Devices” section under user profile/settings that surfaces the existing provider/recipient grids scoped to the logged-in user.
   - Highlight shared providers as read-only with a badge; hide shared items when the feature is disabled.
   - Provide inline onboarding when no providers/recipients exist (“Set up email sending”) with a guided dialog to add both.

2. **Book sending surfaces**
   - In book sender dialog, show only the user’s providers plus any admin-shared providers; disable send when either list is empty and link to settings.
   - Persist the user’s last selection locally (per-user preference) to speed repeat sends.

3. **Forms and validation**
   - Update provider/recipient creation dialogs to include ownership info implicitly (no ability to assign to other users) and to confirm when sharing.
   - Hide sensitive fields (passwords, API keys) from non-owners; require re-entry on edit instead of echoing.

## Testing strategy
- **Unit tests (backend):** cover authorization paths for provider/recipient CRUD and send flows, ensuring cross-user IDs 404/403. Add migration tests using Flyway callbacks or testcontainers to verify legacy data is reassigned to the chosen admin.
- **Integration/e2e (backend):** simulate multi-user scenarios: non-admin sees admin shared provider, cannot edit/delete; deleting a provider does not affect other users’ defaults.
- **Frontend tests:** component tests for book sender empty states, shared provider badges, and settings onboarding; Cypress/UI smoke for add/edit/delete per user.

## Edge cases and rollout considerations
- Instances with only one user should see minimal friction: create provider+recipient wizard and auto-set defaults on first entry.
- If a user deletes their last provider/recipient, quick-send should respond with a clear error and suggest setup.
- Ensure logs and websocket notifications omit credentials and clarify which user initiated an action.
- Document upgrade steps: run migrations, verify the chosen admin owns migrated configs, and instruct other users to add their own settings.

## Task breakdown

### Backend
- Tighten entity mappings: add user-scoped unique constraints on provider/recipient names/emails and harden DTOs to avoid leaking secrets or shared-provider flags to non-admins.
- Repository/authorization sweep: ensure every repository method is user-scoped (or admin-shared aware) and add `existsByIdAndUserId` helpers where missing.
- Service logic: enforce owner/shared checks in CRUD and send flows, keep default selection within a user’s set, and avoid cross-user fallback when deleting defaults.
- Controllers and validation: return 404/403 when IDs aren’t owned; block non-admins from toggling `shared`/`default`; optionally expose `/providers/shared` for admins.
- Migration: Flyway script to move legacy global providers/recipients to a chosen admin’s ownership (with backups), seed per-user preferences, and optionally clone as shared for single-user ease.
- Logging and auditing: scrub secrets in logs, tag send attempts by user, and prepare rate-limiting hooks.

### Frontend
- Settings UI: surface per-user providers/recipients under account settings, badge admin-shared providers, and keep sensitive fields write-only.
- Onboarding: empty-state guidance to create a provider/recipient pair and set defaults; inline quick-setup for single-user instances.
- Book sender dialog: filter lists to the user plus shared providers, disable send when lists are empty, and link to settings; persist last-used selections per user.
- Validation and forms: prevent cross-user assignment, confirm sharing actions, and require credential re-entry on edits.
- Tests: component/e2e coverage for empty states, shared badges, and CRUD happy-path/error cases.

### Migration and rollout
- Preflight: detect legacy global config, select target admin owner, and snapshot legacy tables before migration.
- Data move: copy providers/recipients to per-user tables, set defaults via user preferences, and mark any intended shared providers.
- Post-checks: verify per-user isolation, ensure quick-send fails gracefully when unconfigured, and document admin steps for existing instances.
