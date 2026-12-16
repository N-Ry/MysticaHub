---
paths:
  - "backend/**/*.java"
  - "backend/build.gradle"
---

# backend code style

## Layout

Within each feature package (`auth`, `storage`, `minecraft_server`, `world_change`, etc.), split into `controller`, `service`, `repository`, `model`, and `dto`.

- controller: only converts input and output. Processing goes in service.
- service: business logic. Do not bring HTTP types (such as `ResponseEntity`) into it.
- Do not return entities directly from the API. Convert them to DTOs.

## Writing

- Receive dependencies through the constructor and make them `private final`. `@Autowired` on fields is for tests only. In new code, receive `@Value` config values through the constructor too.
- DTOs are `record`s. A small DTO used only by one controller may be nested inside that controller.
- Use Lombok only for `@Getter` / `@Setter` on entities and similar.
- Logging uses SLF4J. Do not use `printStackTrace` or `System.out` in new code.
- Close `Files.walk` and `Files.list` with try-with-resources.
- Write comments and Javadoc in Japanese, covering reasons or constraints that the code does not show.

## Errors

- For world operation failures, throw `WorldTaskException` with a `WorldErrorCode`. `WorldTaskExceptionHandler` formats it as `{error, code}`.
- When adding a `WorldErrorCode`, also add it to `utils/worldErrors.js` in the frontend and to `worldErrors` in `i18n/ja.js` and `en.js`.
- Do not include exception details or server-internal paths in responses to users.
