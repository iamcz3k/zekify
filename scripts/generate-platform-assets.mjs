import sharp from "sharp";
import { mkdir } from "node:fs/promises";
const source = "assets/zekify-logo-v3.png";
const metadata = await sharp(source).metadata();
if (!metadata.width || !metadata.height || metadata.format !== "png") throw new Error("Official Zekify launcher logo could not be decoded as PNG.");
await mkdir("assets", { recursive: true });
await sharp(source).resize(1024,1024,{fit:"contain",background:{r:9,g:10,b:13,alpha:1}}).png().toFile("assets/icon.png");
await sharp(source).resize(2732,2732,{fit:"contain",background:{r:9,g:10,b:13,alpha:1}}).png().toFile("assets/splash.png");
const nativeIconDir="native-android/res/drawable-nodpi";
await mkdir(nativeIconDir,{recursive:true});
await sharp(source).resize(1024,1024,{fit:"contain",background:{r:0,g:0,b:0,alpha:0}}).webp({lossless:true,method:6}).toFile(nativeIconDir+"/zekify_tv_logo.webp");
// Android adaptive icons reserve a 66.7% central safe zone. Crop a 1.5x version
// into the foreground canvas so the original square artwork fills that visible zone.
await sharp(source).resize(1536,1536,{fit:"contain",background:{r:0,g:0,b:0,alpha:0}})
  .extract({left:256,top:256,width:1024,height:1024})
  .webp({lossless:true,method:6}).toFile(nativeIconDir+"/zekify_launcher_foreground.webp");
const splashDir="android/app/src/main/res/drawable-nodpi";
await mkdir(splashDir,{recursive:true});
await sharp(source).resize(1024,1024,{fit:"contain",background:{r:0,g:0,b:0,alpha:0}}).png().toFile(splashDir+"/zekify_splash_logo.png");
console.log("Generated the original full-colour Zekify launcher artwork.");
