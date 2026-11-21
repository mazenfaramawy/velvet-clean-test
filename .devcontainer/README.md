# Velvet's backend in a GitHub Codespace

Vercel serves the website; this codespace runs the API, so Velvet works on any device without your Mac.
Starting the codespace starts Velvet by itself (`.devcontainer/start.sh`).

## First time
1. Push the code: `git push`.
2. On github.com, open the repo → **Code → Codespaces → Create codespace on main**.
3. Wait for the terminal to print `Velvet API: https://…-8080.app.github.dev` (15-25 minutes the first time).
4. If it says so, make port **8080 Public**: Ports tab → right-click 8080 → Port Visibility → Public.
5. On Vercel, set `VELVET_BACKEND_URL` to that address and redeploy. Once per codespace.

## Every test after that
- github.com → your profile → **Codespaces** → open the Velvet one. Velvet is up 2-3 minutes later.
- It stops by itself when idle. Set the longest idle time (4 hours) in **Settings → Codespaces → Default idle timeout**.
  Visitors using Velvet don't count as activity; only the open codespace tab does.

## Logins
- If you add **Codespaces secrets** (Settings → Codespaces → Secrets, give this repo access) named
  `VELVET_SUPERADMIN_EMAIL` and `VELVET_SUPERADMIN_PASSWORD`, those are used.
- Otherwise strong random ones are made on first start: run `cat ~/velvet-logins.txt` in the codespace terminal.
- Real emails: add `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH`, `SMTP_STARTTLS` the same way.
  Without them, emails are caught by Mailpit and nobody is emailed.

## Free limits
- 60 hours a month of running time on this 2-core machine, plus 15 GB of storage.
- Keep one Velvet codespace (delete extras) so storage stays inside the free amount.
- The codespace keeps its own database between starts. It is separate from your Mac's.
