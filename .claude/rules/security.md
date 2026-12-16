# Security (common)

- This repository is public. Do not write passwords, tokens, keys, server connection details, or personal information in code, comments, tests, docs, or commits.
- Pass secret values through environment variables. Do not display or quote `.env` values. When needed, check only the key names.
- Always enforce permissions in the backend. Hiding buttons in the UI is only for usability and is not a restriction.
- Before loosening authentication, permissions, CORS, CSRF, or Cookie settings, explain the reason and impact and get confirmation first.
- If you find a vulnerability, do not write its details in a public place (commits, PRs, Issues, docs) before it is fixed. Report it directly to the user.
