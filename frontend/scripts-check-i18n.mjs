// Fails if a static t("key") used in the code is missing from messages/en.json.
import { readFileSync, readdirSync, statSync } from "node:fs";
import { join } from "node:path";
const messages = JSON.parse(readFileSync("messages/en.json", "utf8"));
const has = (path) => path.split(".").reduce((o, k) => (o && typeof o === "object" ? o[k] : undefined), messages) !== undefined;
const files = [];
const walk = (d) => readdirSync(d).forEach((f) => { const p = join(d, f); statSync(p).isDirectory() ? walk(p) : /\.tsx?$/.test(f) && files.push(p); });
walk("src");
let missing = 0;
for (const file of files) {
  const src = readFileSync(file, "utf8");
  const bindings = {};
  for (const m of src.matchAll(/const (\w+) = useTranslations\("([\w.]+)"\)/g)) bindings[m[1]] = m[2];
  for (const [name, ns] of Object.entries(bindings)) {
    for (const m of src.matchAll(new RegExp(`\\b${name}\\("([\\w.]+)"`, "g"))) {
      if (!has(`${ns}.${m[1]}`)) { console.log(`${file}: ${ns}.${m[1]}`); missing++; }
    }
  }
}
console.log(missing ? `${missing} missing keys` : "all static keys present");
process.exit(missing ? 1 : 0);
