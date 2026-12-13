import { createHash } from "node:crypto";
import { mkdir, readFile, writeFile, copyFile } from "node:fs/promises";
import { dirname } from "node:path";

const decode = async (source, target, expectedSha) => {
  const encoded = (await readFile(source, "utf8")).trim();
  const bytes = Buffer.from(encoded, "base64");
  const sha = createHash("sha1").update(`blob ${bytes.length}\\0`).update(bytes).digest("hex");
  if (sha !== expectedSha) throw new Error(`Brand asset checksum mismatch for ${source}: ${sha}`);
  await mkdir(dirname(target), { recursive: true });
  await writeFile(target, bytes);
};

await decode("assets/zekify-v3-brand.png.base64", "assets/zekify-logo-v3.png", "a1cb03894e4537afd460945c8a9caef2ff80ecfe");
await decode("assets/zekify-touch-v3.png.base64", "assets/zekify-touch-v3.png", "993dfb2b4a69015e324f70342bf203063615e724");
await decode("assets/zekify-favicon.png.base64", "assets/zekify-favicon.png", "be5116f7d957c52dc9940b135c5f59d1d08ccb57");

await mkdir("public", { recursive: true });
await copyFile("assets/zekify-favicon.png", "public/favicon.png");
await copyFile("assets/zekify-touch-v3.png", "public/apple-touch-icon.png");

const splashDir = "android/app/src/main/res/drawable-nodpi";
await mkdir(splashDir, { recursive: true });
await copyFile("assets/zekify-logo-v3.png", splashDir + "/zekify_splash_logo.png");
await writeFile("android/app/src/main/res/drawable/zekify_splash_background.xml", `<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@android:color/black" />
    <item>
        <bitmap
            android:src="@drawable/zekify_splash_logo"
            android:gravity="center"
            android:antialias="true"
            android:filter="true" />
    </item>
</layer-list>
`);

const stylesPath = "android/app/src/main/res/values/styles.xml";
let styles = await readFile(stylesPath, "utf8");
const launch = styles.match(/<style\\b[^>]*name=["'][^"']*Launch[^"']*["'][^>]*>[\\s\\S]*?<\\/style>/);
if (!launch) throw new Error("Could not find the generated Android launch theme; refusing to leave the launcher icon as splash");
let block = launch[0];
const setItem = (name, value) => {
  const escaped = name.replace(/[.*+?^${}()|[\\]\\\\]/g, "\\\\$&");
  const re = new RegExp(`<item\\\\s+name=["']${escaped}["'][^>]*>[\\s\\S]*?<\\/item>`);
  const item = `<item name="${name}">${value}</item>`;
  if (re.test(block)) block = block.replace(re, item);
  else block = block.replace("</style>", `    ${item}\\n</style>`);
};
setItem("android:windowSplashScreenAnimatedIcon", "@drawable/zekify_splash_logo");
setItem("android:windowSplashScreenBackground", "#000000");
setItem("android:windowSplashScreenIconBackgroundColor", "@android:color/transparent");
setItem("android:windowBackground", "@drawable/zekify_splash_background");
styles = styles.replace(launch[0], block);
await writeFile(stylesPath, styles);
console.log("Applied latest source-repo v3 logo to native splash; preserved original launcher icon.");
