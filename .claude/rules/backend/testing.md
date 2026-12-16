---
paths:
  - "backend/**/*.java"
  - "backend/build.gradle"
---

# backend tests

## Running

- Locally, run only the tests related to the change, specified with `--tests`.
- Do not run the unscoped `test` task or `MysticaHubAPITests` (a `@SpringBootTest`) locally. The whole app starts, and `ddl-auto=update` may change the structure of the connected DB. CI runs everything on a dedicated DB.
- For the same reason, do not run `bootRun` without first checking the connection target.

## Required tests

| Change | Test |
|---|---|
| API addition, permission change | Both allow and deny cases, unauthenticated and for each role |
| service logic | Normal case and the main failures |
| File or ZIP handling | Invalid paths, broken content, and original data remains intact if it fails midway |
| Bug fix | A test that reproduces that bug |

## Writing

- For permissions, `@Import` `SecurityConfig` and `RoleChecker` into `@WebMvcTest`, and make the service a `@MockitoBean` (see `ServerPermissionTest`).
- Test services without starting Spring. Build them with constructors and use Mockito and `@TempDir` (see `WorldExportServiceTest`).
- Do not use real worlds, external APIs (Discord, Gemini), or a real Minecraft server.
- Name tests after the behavior they verify, in English, such as `onlyModeratorsCreateBackups`.
- Do not make a failing test pass by deleting or disabling it.
