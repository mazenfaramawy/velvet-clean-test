# Velvet on a free always-on server (Oracle Cloud Always Free)

The website stays on Vercel. The backend (gateway, services, database) runs on a free Oracle Cloud
server, so Velvet works on any device without your Mac being on and without a tunnel.

```
phone / laptop ──► Vercel (website) ──/api──► https://<ip>.sslip.io ──► Caddy ──► api-gateway ──► services + Postgres
```

- **Cost:** free. Oracle's Always Free tier currently allows 2 Arm cores and 12 GB of memory; Velvet uses about 5 GB.
- **HTTPS without a domain:** `<ip>.sslip.io` resolves to your server's IP, and Caddy gets a free certificate for it.
- **Only ports 80 and 443 are public.** The database, Eureka and the services are reachable only inside Docker.

## One-time setup (about 30 minutes, plus 15-25 minutes of building)

1. **Create the Oracle account** at cloud.oracle.com/free. It asks for a card to verify you; Always Free resources are not charged.
   Pick your **home region** carefully: it can't be changed later.
2. **Create the server:** Compute → Instances → Create instance.
   - Image: **Canonical Ubuntu 24.04**.
   - Shape: **Ampere → VM.Standard.A1.Flex**, **2 OCPUs, 12 GB memory** (labelled Always Free-eligible).
   - Networking: create a new virtual cloud network with a **public subnet** and **assign a public IPv4 address**.
   - SSH keys: **Generate a key pair for me → Save private key**.
   - If it says *out of capacity*, pick another availability domain or try again later.
3. **Let web traffic in:** open the instance → its subnet → the default **security list** → **Add ingress rules**:
   source `0.0.0.0/0`, protocol TCP, destination ports `80,443`.
4. **On your Mac**, put the key in place and push Velvet:
   ```
   mv ~/Downloads/ssh-key-*.key ~/.ssh/velvet-oracle.key
   cd /Users/sheta/FLW26/WERKHAUS/VELVET && deploy/push.sh <server-public-ip>
   ```
   At the end it prints the API address, e.g. `https://141-147-10-20.sslip.io`.
5. **Point Vercel at it:** set `VELVET_BACKEND_URL` to that address (Production) and redeploy.

## After a change

```
deploy/push.sh <server-public-ip>
```
It copies the project over and rebuilds only what changed. Your data on the server is kept.

## Good to know

- The server has **its own database**, separate from your Mac's: groups, venues and bookings you made
  locally don't move over. Your super admin login (from `.env`) does, and so does the demo group if
  `VELVET_SEED_DEMO=true`.
- `.env` (including the email password) is copied to the server so emails work there too.
  Database passwords and service secrets are generated on the server in `.env.server` and never leave it.
- Logs: `ssh -i ~/.ssh/velvet-oracle.key ubuntu@<ip> 'cd velvet && sudo docker compose logs --tail 100 api-gateway'`
