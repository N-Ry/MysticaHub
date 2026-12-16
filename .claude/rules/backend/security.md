---
paths:
  - "backend/src/**"
---

# backend security

## Permissions

- Roles: `ADMIN` > `MODERATOR` > `GUEST`.
- `SecurityConfig` allows any API not written in it for all logged-in users, including GUEST. When adding an API, decide which roles it needs, and add a restriction to `SecurityConfig` if it needs one.
- Rules are applied top-down, and the first match is used. Write narrow conditions first, and watch for omitted HTTP method specifications.
- Permissions that depend on the target's contents or owner are checked in `RoleChecker` or `FileAccessPolicy`. Do not compare roles as strings. Include the role hierarchy in the check.
- Get the acting user from `@AuthenticationPrincipal`. Do not trust request values.
- Locks and role changes must take effect immediately, even while the user is logged in (`AccountStateFilter`). WebSocket is not covered by per-request checks, so disconnect it separately.

## File input

- For paths and file names received from users, `resolve` against the base folder, then `normalize`, and confirm with `startsWith` that the result is not outside it before using it. Compare as `Path` objects, not strings.
- Where possible, make stored names server-generated IDs.
- Handle ZIP files with `WorldArchive`. It has path, expanded-size, and CRC checks. Do not extract on your own.
- Check the size limit and free space before writing.

## Other

- Hash passwords with `PasswordEncoder`. Do not include passwords or hashes in responses or logs.
- Build SQL with JPA parameters. Do not concatenate strings.
- When putting user input into a Minecraft command, make sure line breaks and similar cannot send a separate command.
