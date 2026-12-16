---
paths:
  - "frontend/**"
---

# frontend checks

No automated tests exist. After making changes, verify the following.

1. `npm run lint`: do not add new errors or warnings. Do not fix existing ones unless asked. CI does not run this, so always check locally.
2. `npm run build`: must succeed.
3. When you change appearance or behavior, check on screen:
   - Japanese and English (page titles are in English in both)
   - Light and dark mode
   - Smartphone width
   - Loading, empty, and failure states
   - If the display changes by permission, each role

The local backend may be connected to real data. Do not save, delete, or run server operations to verify things without asking first.
Report any item you could not verify as not verified. Do not add `eslint-disable` just to pass lint.
