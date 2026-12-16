---
paths:
  - "frontend/src/**"
---

# frontend code style

## Layout

- `features/<feature>/`: screens. Parts used only by that screen go in `components/`; sub-screens go in `pages/`.
- `components/common/`: parts used by multiple screens. `components/layouts/`: page frames.
- `api/`: communication with the backend. Do not call `fetch` directly from components.
- `utils/`: display-independent logic. `context/`: login info and notifications. `routes/`: screen routing.

## Writing

- Write JavaScript function components. New files use 4 spaces, double quotes, semicolons, and no spaces inside braces, such as `{useState}`. In existing files, follow their style.
- When importing your own files, include the extension (`.js`, `.jsx`).
- Make each component a pair: `Name/Name.jsx` and `Name/Name.module.css`.
- Write comments in Japanese, only for reasons or constraints that the code does not show.
- Add a new dependency only when existing ones or standard features are not enough.

## Parts and styling

- Use `Page` for pages, `Card` for frames, `Buttons.jsx` for buttons, and `Modals.jsx` for dialogs. Check `components/common/` before creating a similar part.
- Use the CSS variables in `index.css` for colors, corner radii, and motion. Do not write colors directly. When adding a color variable, also decide its dark mode value.
- Icons are Bootstrap Icons (`bi bi-...`). Icon-only buttons need an `aria-label`.

## Communication and errors

- Add `credentials: "include"` to `fetch`.
- On failure, throw an `Error` with `status` and `code` (see `api/exportApi.js`).
- Show messages with `useError` / `useSuccess`. Build text with `getFriendlyErrorMessage`, or with `getWorldErrorMessage` for world APIs. Do not display backend messages as-is.
- When loading in `useEffect`, use a cleanup flag to ignore stale results (see `WorldDownloadPanel.jsx`).
- Wrap admin-only screens in `AdminRoute`. Whether an operation is allowed follows values the API returns, such as `canDownload`.
