# Super Admin provisioning

Use the existing authorized account on an established installation. Cloning the repository does not copy accounts. Public registration creates students. The Staff and Admin request forms cannot grant Super Admin access.

The [database access policy](DATABASE_ACCESS_POLICY.md) applies before live work. Agents must wait for the owner to open pgAdmin and confirm the current task, verify the approved connection identity through the existing datasource and obtain separate approval for significant account changes. Never share credentials, password hashes, activation links or session tokens in Git, terminal output or support messages.

## When an authorized Super Admin already exists

For ordinary Staff and Admin onboarding, use the [request queue](../campus-backend/README.md#account-requests). Verify the applicant independently and configure SMTP before sending invitations.

If the owner specifically authorizes an additional Super Admin, an existing Super Admin can sign in, open [Users](http://localhost:5173/admin/users), identify the correct existing account, choose `SUPER_ADMIN` in the role selector and confirm. Double-check the identity and scope before confirming. The [account service](../campus-backend/src/main/java/com/campusfix/AccountService.java) prevents self-modification through this action, revokes the target's sessions and records a role change. The new reviewer signs in again.

## First account on a new installation only

There is no default password or migration that creates an administrator. The [existing AuthService runner](../campus-backend/src/main/java/com/campusfix/AuthService.java) supports explicit, one-time provisioning at startup. It checks whether the supplied email exists. It **does not check whether another Super Admin exists**. Do not use this mechanism for routine startup, recovery or account upgrades.

1. The owner verifies that this is a new installation, authorizes the account and completes the [database preflight](../campus-backend/database/MIGRATION_GUIDE.md). Keep both bootstrap variables absent during schema verification.
2. Use the standard password policy. Choose a dedicated, unused email address and a unique random password of at least 10 characters and at most 72 UTF-8 bytes. Check that the six-character development exception is disabled.
3. For one authorized backend run, supply `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` privately in the process environment using a secret manager. Keep values out of command history, shared profiles, Vite, scripts and templates.
4. Start [the backend](../campus-backend/README.md#local-startup) once. With both values absent the runner skips provisioning. A missing password or invalid email setting can fail startup. An address already in use is left unchanged. A new address receives a BCrypt password, the `SUPER_ADMIN` role and a `BOOTSTRAP_ADMIN` audit event.
5. Remove both variables from the launch environment immediately after this run, including on failure. Stop the one-time process and use the normal backend configuration for subsequent starts. Verify access through [login](http://localhost:5173/login) and the restricted account request queue. Keep the credentials in the owner's private secret store.

If access fails, stop and contact the owner. Never insert users directly, reset an existing account or retry provisioning with different addresses as a workaround.
