import sharp from "sharp";
import { mkdir, writeFile, copyFile } from "node:fs/promises";

const sourceUrl = "https://zekify.cc.cd/navyicon.png";
const response = await fetch(sourceUrl, { redirect: "follow", signal: AbortSignal.timeout(30000) });
if (!response.ok) throw new Error(`Could not fetch the official Zekify navy icon: HTTP ${response.status}`);
const bytes = Buffer.from(await response.arrayBuffer());
if (bytes.length < 1024) throw new Error("The downloaded navyicon.png is unexpectedly small.");
const metadata = await sharp(bytes).metadata();
if (metadata.format !== "png" || !metadata.width || !metadata.height) {
  throw new Error("The official navyicon.png is not a valid PNG image.");
}
if (metadata.width < 256 || metadata.height < 256) {
  throw new Error(`The official navyicon.png is too small: ${metadata.width}x${metadata.height}`);
}

const inAppUrl = "https://zekify.cc.cd/navyicon2.png";
const inAppResponse = await fetch(inAppUrl, { redirect: "follow", signal: AbortSignal.timeout(30000) });
if (!inAppResponse.ok) throw new Error(`Could not fetch the official in-app navyicon2.png: HTTP ${inAppResponse.status}`);
const inAppBytes = Buffer.from(await inAppResponse.arrayBuffer());
if (inAppBytes.length < 1024) throw new Error("The downloaded navyicon2.png is unexpectedly small.");
const inAppMetadata = await sharp(inAppBytes).metadata();
if (inAppMetadata.format !== "png" || !inAppMetadata.width || !inAppMetadata.height || inAppMetadata.width < 256 || inAppMetadata.height < 256) {
  throw new Error("The official navyicon2.png is invalid or too small.");
}

await mkdir("assets", { recursive: true });
await writeFile("assets/navyicon.png", bytes);
await writeFile("assets/navyicon2.png", inAppBytes);
await sharp(bytes)
  .resize(1024, 1024, { fit: "contain", background: { r: 0, g: 0, b: 0, alpha: 0 } })
  .png()
  .toFile("assets/zekify-logo-v3.png");
await sharp(inAppBytes)
  .resize(1024, 1024, { fit: "contain", background: { r: 0, g: 0, b: 0, alpha: 0 } })
  .webp({ lossless: true, method: 6 })
  .toFile("assets/zekify-tv-logo.webp");
await mkdir("native-android/res/drawable-nodpi", { recursive: true });
await copyFile("assets/zekify-tv-logo.webp", "native-android/res/drawable-nodpi/zekify_tv_logo.webp");
console.log(`Fetched navyicon.png (${metadata.width}x${metadata.height}) for the launcher and navyicon2.png (${inAppMetadata.width}x${inAppMetadata.height}) for in-app branding and splash.`);
