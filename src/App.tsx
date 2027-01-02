import { useEffect, useMemo, useRef, useState } from "react";
import Hls from "hls.js";
import { App as CapacitorApp } from "@capacitor/app";
import { Capacitor } from "@capacitor/core";
import { ArrowLeft, Expand, Menu, Pause, Play, RefreshCw, Sun, Volume2, Download, X, Gauge, Bug, Share2, PictureInPicture2, HardDrive, Bell } from "lucide-react";
import { openUrl } from "@tauri-apps/plugin-opener";
import { WebviewWindow } from "@tauri-apps/api/webviewWindow";
import { ScreenOrientation } from "@capacitor/screen-orientation";
import zekifyLogo from "../assets/zekify-logo-v3.png";
const API = (import.meta.env.VITE_STREAM_API_BASE || "https://laczekstream.qzz.io").replace(/\/$/, "");
type Team = { name?: string; badge?: string };
type Source = { id?: string; streamNo?: number; source?: string; language?: string; hd?: boolean; embedUrl?: string };
type Match = { id: string; title?: string; league?: string; date?: number; status: "live" | "upcoming"; available?: boolean; teams?: {home?:Team;away?:Team}; sources?: Source[] };
type DesktopUpdate = { version: string; url: string; fileName: string };
const SPORTS=[["football","Football"],["basketball","Basketball"],["tennis","Tennis"],["cricket","Cricket"],["rugby","Rugby"],["motor-sports","Motorsport"],["hockey","Hockey"],["volleyball","Volleyball"],["baseball","Baseball"],["american-football","Am. Football"],["badminton","Badminton"],["fight","Fighting"],["cycling","Cycling"],["handball","Handball"],["australian-football","Aussie Rules"]] as const;
const compareVersion = (left:string,right:string) => { const a=left.replace(/^v/i,"").split(/[.+-]/).map(Number),b=right.replace(/^v/i,"").split(/[.+-]/).map(Number); for(let i=0;i<Math.max(a.length,b.length);i++){const x=a[i]||0,y=b[i]||0;if(x!==y)return x-y;}return 0; };
const localTime = (value?: number) => value ? new Intl.DateTimeFormat(undefined,{weekday:"short",day:"numeric",month:"short",hour:"2-digit",minute:"2-digit"}).format(new Date(value)) : "Kickoff TBC";

function Ball({small=false}:{small?:boolean}) {
 return <svg className={small?"ball-icon small":"ball-icon"} viewBox="0 0 48 48" aria-hidden="true"><circle cx="24" cy="24" r="21" fill="#f4f4f4"/><path d="m24 12 8 6-3 9H19l-3-9z" fill="#ff8a3d"/><path d="m24 12 0-8 11-3 6 8-9 9M32 18l9-9 6 9-4 11-11-2M29 27l14 2-1 12-11 5-2-19M19 27l-2 19-11-5-1-12 14-2M16 18 7 9l6-8 11 3v8" fill="none" stroke="#171717" strokeWidth="2" strokeLinejoin="round"/></svg>;
}
function BrandIcon({kind}:{kind:"x"|"tiktok"|"instagram"|"mail"}) {
 if(kind==="x") return <svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M18.9 2H22l-6.8 7.8L23.2 22h-6.3L12 14.6 5.6 22H2.4l7.3-8.4L1.8 2h6.5l4.5 6.8L18.9 2Zm-1.1 18h1.7L7.3 3.9H5.5L17.8 20Z"/></svg>;
 if(kind==="tiktok") return <svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M19.6 5.7a5.7 5.7 0 0 1-3.5-4.2V1h-4.2v14.3a2.8 2.8 0 1 1-2.8-2.8c.4 0 .8.1 1.1.2V8.4a7 7 0 1 0 5.9 6.9V8a9.8 9.8 0 0 0 5.2 1.5V5.3c-.6 0-1.2.1-1.7.4Z"/></svg>;
 if(kind==="instagram") return <svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M7 2h10a5 5 0 0 1 5 5v10a5 5 0 0 1-5 5H7a5 5 0 0 1-5-5V7a5 5 0 0 1 5-5Zm0 2.2A2.8 2.8 0 0 0 4.2 7v10A2.8 2.8 0 0 0 7 19.8h10a2.8 2.8 0 0 0 2.8-2.8V7A2.8 2.8 0 0 0 17 4.2H7Zm5 2.3a5.5 5.5 0 1 1 0 11 5.5 5.5 0 0 1 0-11Zm0 2.2a3.3 3.3 0 1 0 0 6.6 3.3 3.3 0 0 0 0-6.6Zm5.8-3.4a1.3 1.3 0 1 1 0 2.6 1.3 1.3 0 0 1 0-2.6Z"/></svg>;
 return <svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M3 4h18a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Zm9 9.2L3.3 6.1v11.8h17.4V6.1L12 13.2Zm0-2.7L20.1 6H3.9l8.1 4.5Z"/></svg>;
}
function TeamBadge({team,size="normal"}:{team?:Team,size?:"normal"|"large"}) {
 const [bad,setBad]=useState(false);
 const src=team?.badge?.startsWith("/")?API+team.badge:team?.badge;
 return <span className={"team-badge "+(size==="large"?"large":"")}>{src&&!bad?<img src={src} alt="" onError={()=>setBad(true)}/>:<Ball small/>}</span>;
}
export default function App() {
 const [matches,setMatches]=useState<Match[]>([]);
 const [tab,setTab]=useState<"live"|"upcoming">("live");
 const [selectedSport,setSelectedSport]=useState("football");
 const [leagueFilter,setLeagueFilter]=useState("All");
 const [searchQuery,setSearchQuery]=useState("");
 const [loading,setLoading]=useState(true),[error,setError]=useState("");
 const [selected,setSelected]=useState<Match|null>(null),[detail,setDetail]=useState<Match|null>(null);
 const [playing,setPlaying]=useState(false),[sourceIndex,setSourceIndex]=useState(0),[streamError,setStreamError]=useState("");
 const [retry,setRetry]=useState(0),[fillMode,setFillMode]=useState(true),[menuOpen,setMenuOpen]=useState(false),[controlsVisible,setControlsVisible]=useState(true),[isPaused,setIsPaused]=useState(false);
 const [gestureOverlay,setGestureOverlay]=useState<"brightness"|"volume"|null>(null),[brightness,setBrightness]=useState(0.7),[volume,setVolume]=useState(0.7);
 const gestureStart=useRef<{x:number;y:number}|null>(null);
 const videoWrap=useRef<HTMLDivElement>(null),videoRef=useRef<HTMLVideoElement>(null);
 const timezone=Intl.DateTimeFormat().resolvedOptions().timeZone||"device local time";
 const isTv=import.meta.env.VITE_ZEKIFY_TARGET==="tv"||import.meta.env.VITE_ZEKIFY_TARGET==="firetv"||/Android TV|AFT|Fire TV/i.test(navigator.userAgent);
 const isDesktop=import.meta.env.VITE_ZEKIFY_TARGET==="desktop";
 const desktopVersion=import.meta.env.VITE_ZEKIFY_VERSION||"0.0.0";
 const [desktopUpdate,setDesktopUpdate]=useState<DesktopUpdate|null>(null);
 const [desktopPanel,setDesktopPanel]=useState<"settings"|"updates"|"tools"|null>(null);
 const [releaseHistory,setReleaseHistory]=useState<any[]>([]);
 const [desktopSettings,setDesktopSettings]=useState(()=>({autoRefresh:localStorage.getItem("zekify.desktop.autoRefresh")!=="false",reduceMotion:localStorage.getItem("zekify.desktop.reduceMotion")==="true",reminderNotices:localStorage.getItem("zekify.desktop.reminderNotices")!=="false"}));
 const [cacheNotice,setCacheNotice]=useState(false);
 const [reminderMessage,setReminderMessage]=useState("");
 const [usageBytes,setUsageBytes]=useState(()=>Number(localStorage.getItem("zekify.desktop.usageBytes")||0));
 const [speedTest,setSpeedTest]=useState<{status:string;ping?:number;download?:number;upload?:number}>({status:"Not tested"});
 const [updatesEmail,setUpdatesEmail]=useState(()=>localStorage.getItem("zekify.desktop.updatesEmail")||"");
 const [updatesEmailInput,setUpdatesEmailInput]=useState(()=>localStorage.getItem("zekify.desktop.updatesEmail")||"");
 const [updatesStatus,setUpdatesStatus]=useState("Not subscribed yet.");
 const [updatesBusy,setUpdatesBusy]=useState(false);
 const [reminders,setReminders]=useState<Array<{id:string;title:string;date:number;fired?:boolean}>>(()=>{try{return JSON.parse(localStorage.getItem("zekify.desktop.reminders")||"[]");}catch{return [];}});
 useEffect(()=>{
  if(!isDesktop)return;
  let cancelled=false;
  const check=async()=>{
   try{
    const response=await fetch("https://api.github.com/repos/iamcz3k/zekify/releases?per_page=20",{headers:{Accept:"application/vnd.github+json"}});
    if(!response.ok)throw new Error("Release lookup failed");
    const releases=await response.json();
    const isWindows=/Windows/i.test(navigator.userAgent);
    const extension=isWindows?".exe":".AppImage";
    for(const release of releases){
     if(release.draft||release.prerelease)continue;
     const version=String(release.tag_name||"").replace(/^v/i,"");
     if(!version||compareVersion(version,desktopVersion)<=0)continue;
     const prefix=isWindows?"Zekify-Desktop-Windows-v":"Zekify-Desktop-Linux-v";
     const asset=(release.assets||[]).find((item:any)=>String(item.name||"").startsWith(prefix)&&String(item.name||"").endsWith(extension));
     if(asset?.browser_download_url){if(!cancelled)setDesktopUpdate({version,url:asset.browser_download_url,fileName:asset.name});return;}
    }
    if(!cancelled)setDesktopUpdate(null);
   }catch{ /* Keep the app usable when GitHub is temporarily unreachable. */ }
  };
  void check();
  const interval=window.setInterval(()=>void check(),6*60*60*1000);
  return()=>{cancelled=true;window.clearInterval(interval);};
 },[isDesktop,desktopVersion]);
 useEffect(()=>{
  localStorage.setItem("zekify.desktop.reminders",JSON.stringify(reminders));
 },[reminders]);
 useEffect(()=>{
  if(!isDesktop||typeof PerformanceObserver==="undefined")return;
  const add=(entries:PerformanceEntryList)=>{const bytes=Array.from(entries).reduce<number>((sum,entry)=>sum+((entry as PerformanceResourceTiming).transferSize||0),0);if(bytes>0)setUsageBytes(value=>{const next=value+bytes;localStorage.setItem("zekify.desktop.usageBytes",String(next));return next;});};
  add(performance.getEntriesByType("resource"));
  const observer=new PerformanceObserver(list=>add(list.getEntries()));
  try{observer.observe({type:"resource",buffered:false});}catch{}
  return()=>observer.disconnect();
 },[isDesktop]);
 useEffect(()=>{
  if(!isDesktop||!desktopSettings.reminderNotices)return;
  const check=()=>{const now=Date.now();setReminders(current=>current.map(item=>{if(!item.fired&&item.date-15*60*1000<=now&&item.date>now){setReminderMessage(item.title+" starts in 15 minutes.");if("Notification" in window&&Notification.permission==="granted")new Notification("Zekify match reminder",{body:item.title+" starts in 15 minutes."});return {...item,fired:true};}return item;}));};
  check();const timer=window.setInterval(check,30000);return()=>window.clearInterval(timer);
 },[isDesktop,desktopSettings.reminderNotices]);
 useEffect(()=>{
  document.documentElement.classList.toggle("zekify-reduce-motion",isDesktop&&desktopSettings.reduceMotion);
  return()=>document.documentElement.classList.remove("zekify-reduce-motion");
 },[isDesktop,desktopSettings.reduceMotion]);
 useEffect(()=>{
  localStorage.setItem("zekify.desktop.autoRefresh",String(desktopSettings.autoRefresh));
  localStorage.setItem("zekify.desktop.reduceMotion",String(desktopSettings.reduceMotion));
  localStorage.setItem("zekify.desktop.reminderNotices",String(desktopSettings.reminderNotices));
 },[desktopSettings]);
 useEffect(()=>{
  if(!isDesktop||!desktopSettings.autoRefresh)return;
  const timer=window.setInterval(()=>void load(),5*60*1000);
  return()=>window.clearInterval(timer);
 },[isDesktop,desktopSettings.autoRefresh,selectedSport]);
 useEffect(()=>{
  if(!isDesktop)return;
  const handler=(event:KeyboardEvent)=>{
   if(event.key==="Escape"&&desktopPanel){setDesktopPanel(null);return;}
   if(!playing)return;
   const video=videoRef.current;
   if(event.code==="Space"){event.preventDefault();togglePlayback();}
   else if(event.key.toLowerCase()==="f"){event.preventDefault();void toggleFullscreen();}
   else if(event.key.toLowerCase()==="m"&&video){video.muted=!video.muted;}
   else if(event.key==="ArrowUp"&&video){event.preventDefault();video.volume=Math.min(1,video.volume+.05);setVolume(video.volume);}
   else if(event.key==="ArrowDown"&&video){event.preventDefault();video.volume=Math.max(0,video.volume-.05);setVolume(video.volume);}
  };
  window.addEventListener("keydown",handler);return()=>window.removeEventListener("keydown",handler);
 },[isDesktop,playing,desktopPanel]);
 useEffect(()=>{
  if(!isTv)return;
  const onKeyDown=(event:KeyboardEvent)=>{
   if(event.key==="Escape"||event.key==="Backspace"){
    if(menuOpen){setMenuOpen(false);event.preventDefault();}
    else if(playing){void exitPlayer();event.preventDefault();}
    else if(selected){backToMatches();event.preventDefault();}
    return;
   }
   const vectors:Record<string,[number,number]>={ArrowUp:[0,-1],ArrowDown:[0,1],ArrowLeft:[-1,0],ArrowRight:[1,0]};
   const vector=vectors[event.key];if(!vector)return;
   const [dx,dy]=vector;
   const nodes=Array.from(document.querySelectorAll<HTMLElement>(".tv-mode button:not([disabled]), .tv-mode input:not([disabled])")).filter(node=>node.getClientRects().length>0);
   if(!nodes.length)return;
   event.preventDefault();
   const current=document.activeElement as HTMLElement|null;
   const origin=current&&nodes.includes(current)?current.getBoundingClientRect():null;
   if(!origin){nodes[0].focus();return;}
   const ox=origin.left+origin.width/2,oy=origin.top+origin.height/2;
   const ranked=nodes.filter(node=>node!==current).map(node=>{
    const rect=node.getBoundingClientRect(),x=rect.left+rect.width/2,y=rect.top+rect.height/2;
    const primary=(x-ox)*dx+(y-oy)*dy,secondary=Math.abs((x-ox)*dy-(y-oy)*dx);
    return {node,primary,score:primary+secondary*1.65};
   }).filter(item=>item.primary>4).sort((a,b)=>a.score-b.score);
   ranked[0]?.node.focus();
  };
  window.addEventListener("keydown",onKeyDown);
  return()=>window.removeEventListener("keydown",onKeyDown);
 },[isTv,menuOpen,playing,selected]);
 async function load(){
  const cacheKey="zekify.desktop.matches."+selectedSport;
  const cached=localStorage.getItem(cacheKey);
  if(cached){try{const parsed=JSON.parse(cached);if(Array.isArray(parsed)){setMatches(parsed);setCacheNotice(true);}}catch{localStorage.removeItem(cacheKey);}}
  setLoading(!cached);setError("");
  try{
   const response=await fetch(API+"/api/public/football-streams?mode=matches&sport="+encodeURIComponent(selectedSport),{headers:{Accept:"application/json"}});
   if(!response.ok) throw new Error("Sports service returned "+response.status);
   const payload=await response.json(),list=payload.data;
   if(!payload.success||!Array.isArray(list)) throw new Error("Sports service returned unexpected match data");
   setMatches(list as Match[]);
   localStorage.setItem(cacheKey,JSON.stringify(list));
   setCacheNotice(false);
  }catch(e){setError(e instanceof Error?e.message:"Could not load matches");if(cached){setCacheNotice(true);setError("");}}
  finally{setLoading(false);}
 }
 useEffect(()=>{void load();},[selectedSport]);
 const leagues=useMemo(()=>["All",...Array.from(new Set(matches.map(m=>(m.league||"Other competitions").trim()).filter(Boolean))).sort((a,b)=>a.localeCompare(b))],[matches]);
 const visible=useMemo(()=>{
  const query=searchQuery.trim().toLocaleLowerCase();
  return matches.filter(m=>{
   if(m.status!==tab)return false;
   const league=(m.league||"Other competitions").trim();
   if(leagueFilter!=="All"&&league!==leagueFilter)return false;
   if(query){const haystack=[m.title,m.league,m.teams?.home?.name,m.teams?.away?.name].filter(Boolean).join(" ").toLocaleLowerCase();if(!haystack.includes(query))return false;}
   return true;
  }).sort((a,b)=>(a.date??0)-(b.date??0));
 },[matches,tab,leagueFilter,searchQuery]);
 async function openMatch(match:Match){
  setSelected(match);setDetail(null);setPlaying(false);setSourceIndex(0);setStreamError("");setRetry(0);setFillMode(true);
  try{await ScreenOrientation.lock({orientation:"portrait"});}catch{}
  try{
   const response=await fetch(API+"/api/public/football-streams?mode=detail&sport="+encodeURIComponent(selectedSport)+"&id="+encodeURIComponent(match.id));
   if(!response.ok) throw new Error("Match details unavailable");
   const payload=await response.json();
   if(!payload.success||!payload.data) throw new Error("No stream details were returned");
   setDetail(payload.data as Match);
  }catch(e){setStreamError(e instanceof Error?e.message:"Could not load match details");}
 }
 async function startPlayer(){
  if(!detail?.sources?.length){setStreamError("No stream sources are available for this match yet.");return;}
  setControlsVisible(true);setIsPaused(false);
  try{await ScreenOrientation.lock({orientation:"landscape"});}catch{}
  setPlaying(true);
 }
 async function exitPlayer(){
  setPlaying(false);setControlsVisible(true);
  try{await ScreenOrientation.lock({orientation:"portrait"});}catch{try{await ScreenOrientation.unlock();}catch{}}
 }
 function backToMatches(){
  if(playing){void exitPlayer();return;}
  setSelected(null);setDetail(null);setStreamError("");
 }
 useEffect(()=>{
  let listener:{remove:()=>Promise<void>}|undefined;
  if(!Capacitor.isNativePlatform())return;
  void CapacitorApp.addListener("backButton",()=>{
   if(menuOpen){setMenuOpen(false);return;}
   if(playing){void exitPlayer();return;}
   if(selected){backToMatches();return;}
  }).then(handle=>{listener=handle;});
  return()=>{void listener?.remove();};
 },[playing,selected,menuOpen]);
 useEffect(()=>()=>{void ScreenOrientation.lock({orientation:"portrait"});},[]);
 const sources=detail?.sources??[];
 const active=sources[sourceIndex];
 const stream=active?.embedUrl?.startsWith("/")?API+active.embedUrl:active?.embedUrl??"";
 useEffect(()=>{if(videoRef.current)videoRef.current.volume=volume;},[volume,playing]);
 useEffect(()=>{
  const video=videoRef.current;
  if(!video||!stream||!playing)return;
  let hls:Hls|undefined,cancelled=false;
  const fail=()=>{if(!cancelled)setStreamError("This source is not responding. Try another source.");};
  setStreamError("");
  if(Hls.isSupported()){
   hls=new Hls({enableWorker:true,maxBufferLength:20,manifestLoadingMaxRetry:4,levelLoadingMaxRetry:5,fragLoadingMaxRetry:5});
   hls.loadSource(stream);hls.attachMedia(video);
   hls.on(Hls.Events.ERROR,(_event,data)=>{if(!data.fatal)return;if(data.type===Hls.ErrorTypes.MEDIA_ERROR)hls?.recoverMediaError();else fail();});
  }else if(video.canPlayType("application/vnd.apple.mpegurl")){video.src=stream;video.onerror=fail;}
  else fail();
  return()=>{cancelled=true;hls?.destroy();video.pause();video.removeAttribute("src");video.load();};
 },[stream,retry,playing]);
 async function runDesktopSpeedTest(){
  setSpeedTest({status:"Testing connection…"});
  try{
   const pingStart=performance.now();
   const pingResponse=await fetch("https://speed.cloudflare.com/__down?bytes=0&zekify="+Date.now(),{cache:"no-store"});
   if(!pingResponse.ok)throw new Error("Ping test failed");
   await pingResponse.arrayBuffer();
   const ping=Math.round(performance.now()-pingStart);
   const downloadBytes=5000000,downloadStart=performance.now();
   const downloadResponse=await fetch("https://speed.cloudflare.com/__down?bytes="+downloadBytes+"&zekify="+Date.now(),{cache:"no-store"});
   if(!downloadResponse.ok)throw new Error("Download test failed");
   const downloaded=await downloadResponse.arrayBuffer();
   const downloadSeconds=Math.max((performance.now()-downloadStart)/1000,.001);
   const download=Number((downloaded.byteLength*8/downloadSeconds/1000000).toFixed(1));
   const uploadBytes=1000000,uploadStart=performance.now();
   const uploadResponse=await fetch("https://speed.cloudflare.com/__up",{method:"POST",body:new Blob([new Uint8Array(uploadBytes)]),headers:{"Content-Type":"application/octet-stream"}});
   if(!uploadResponse.ok)throw new Error("Upload test failed");
   await uploadResponse.arrayBuffer();
   const uploadSeconds=Math.max((performance.now()-uploadStart)/1000,.001);
   const upload=Number((uploadBytes*8/uploadSeconds/1000000).toFixed(1));
   setSpeedTest({status:"Complete",ping,download,upload});
  }catch(e){setSpeedTest({status:e instanceof Error?e.message:"Speed test unavailable"});}
 }
 async function manageUpdatesSubscription(action:"subscribe"|"status"|"unsubscribe"){
  const email=(action==="unsubscribe"?updatesEmail:updatesEmailInput).trim().toLowerCase();
  if(!email||!email.includes("@")||email.lastIndexOf(".")<email.indexOf("@")){setUpdatesStatus("Enter a valid email address.");return;}
  setUpdatesBusy(true);setUpdatesStatus(action==="subscribe"?"Subscribing…":action==="unsubscribe"?"Unsubscribing…":"Checking subscription…");
  try{
   const response=await fetch("https://zekify-updates-api.laczekstream.workers.dev"+(action==="status"?"/status?email="+encodeURIComponent(email):action==="unsubscribe"?"/unsubscribe":"/subscribe"),{method:action==="status"?"GET":"POST",...(action==="status"?{}:{headers:{"Content-Type":"application/json"},body:JSON.stringify(action==="subscribe"?{email,oldEmail:updatesEmail===email?"":updatesEmail,consent:true}:{email})})});
   const payload=await response.json();
   if(!response.ok||!payload.success)throw new Error(payload.message||"The updates service is temporarily unavailable.");
   if(action==="subscribe"){setUpdatesEmail(email);setUpdatesEmailInput(email);localStorage.setItem("zekify.desktop.updatesEmail",email);setUpdatesStatus("You are subscribed to Zekify updates.");}
   else if(action==="unsubscribe"){setUpdatesEmail("");setUpdatesEmailInput("");localStorage.removeItem("zekify.desktop.updatesEmail");setUpdatesStatus("You are unsubscribed from Zekify updates.");}
   else setUpdatesStatus(payload.subscribed?"Subscribed · "+email:"Not subscribed · "+email);
  }catch(e){setUpdatesStatus(e instanceof Error?e.message:"Could not update subscription.");}
  finally{setUpdatesBusy(false);}
 }
 async function openDesktopBugReport(){
  const body=encodeURIComponent("Zekify Desktop bug report\n\nApp version: "+desktopVersion+"\nPlatform: "+navigator.platform+"\nUser agent: "+navigator.userAgent+"\n\nWhat happened?\n\nSteps to reproduce:\n");
  await openUrl("mailto:laczekrsa@proton.me?subject="+encodeURIComponent("Zekify Desktop bug report")+"&body="+body);
 }
 async function shareDesktopApp(){
  const url="https://github.com/iamcz3k/zekify/releases/latest";
  try{if(navigator.share)await navigator.share({title:"Zekify",text:"Watch live sports with Zekify.",url});else await navigator.clipboard.writeText(url);setReminderMessage("Zekify share link ready.");}
  catch{try{await navigator.clipboard.writeText(url);setReminderMessage("Zekify link copied.");}catch{setReminderMessage("Could not share the link on this device.");}}
 }
 async function togglePictureInPicture(){
  const video=videoRef.current as (HTMLVideoElement&{requestPictureInPicture?:()=>Promise<PictureInPictureWindow>})|null;
  if(!video||!video.requestPictureInPicture){setReminderMessage("Picture-in-picture is not supported by this desktop runtime.");return;}
  try{if(document.pictureInPictureElement)await document.exitPictureInPicture();else await video.requestPictureInPicture();}catch{setReminderMessage("Could not open the floating player.");}
 }
 async function toggleFullscreen(){
  const el=videoWrap.current;if(!el)return;
  try{if(!document.fullscreenElement)await el.requestFullscreen?.();else await document.exitFullscreen();}catch{}
 }
 function togglePlayback(){
  const video=videoRef.current;if(!video)return;
  if(video.paused){void video.play().then(()=>setIsPaused(false)).catch(()=>setIsPaused(true));}
  else{video.pause();setIsPaused(true);}
 }
 const home=detail?.teams?.home??selected?.teams?.home,away=detail?.teams?.away??selected?.teams?.away;
 return <main className={"app-shell"+(isTv?" tv-mode":"")+(isDesktop?" desktop-mode":"")} onContextMenu={e=>e.preventDefault()}>
  {!playing&&<header className="topbar"><div className="brand"><img className="brand-logo" src={zekifyLogo} alt="Zekify" /><span>ZEKIFY</span></div><div className="header-actions"><span className="live-dot">{SPORTS.find(s=>s[0]===selectedSport)?.[1].toUpperCase()??"SPORTS"}</span><button className="menu-btn" aria-label="Open LiveScore" onClick={()=>{if(isDesktop)void openUrl("https://www.livescore.com/en/");else window.open("https://www.livescore.com/en/","_blank","noopener,noreferrer");}}>LiveScore</button><button className="menu-btn" aria-label="Open menu" onClick={()=>setMenuOpen(true)}><Menu size={17}/> Menu</button></div></header>}
  {!playing&&<nav className="sport-strip" aria-label="Choose sport">{SPORTS.map(([key,label])=><button key={key} className={selectedSport===key?"active":""} onClick={()=>{setSelectedSport(key);setLeagueFilter("All");setSearchQuery("");setSelected(null);setDetail(null);setError("");}}>{label}</button>)}</nav>}
  {desktopUpdate&&<section className="desktop-update-banner" role="status"><div className="desktop-update-copy"><span className="desktop-update-eyebrow">UPDATE AVAILABLE</span><strong>Zekify {desktopUpdate.version} is ready</strong><small>{desktopUpdate.fileName}</small></div><button className="desktop-update-action" onClick={()=>void openUrl(desktopUpdate.url)}><Download size={15}/> Download update</button><button className="desktop-update-dismiss" aria-label="Dismiss update notice" onClick={()=>setDesktopUpdate(null)}><X size={16}/></button></section>}
  {reminderMessage&&<div className="desktop-reminder-toast" role="status">{reminderMessage}<button onClick={()=>setReminderMessage("")}>Dismiss</button></div>}
  {desktopPanel&&<div className="desktop-panel-backdrop" onClick={()=>setDesktopPanel(null)}><section className="desktop-panel" onClick={e=>e.stopPropagation()}><header><div><span className="eyebrow">ZEKIFY DESKTOP</span><h2>{desktopPanel==="settings"?"Settings":desktopPanel==="updates"?"Update history":"App tools"}</h2></div><button onClick={()=>setDesktopPanel(null)} aria-label="Close panel">×</button></header>{desktopPanel==="settings"?<div className="desktop-settings"><label><span><b>Automatic match refresh</b><small>Refresh match data every five minutes.</small></span><input type="checkbox" checked={desktopSettings.autoRefresh} onChange={e=>setDesktopSettings(v=>({...v,autoRefresh:e.target.checked}))}/></label><label><span><b>Reduce motion</b><small>Prefer simpler transitions and less movement.</small></span><input type="checkbox" checked={desktopSettings.reduceMotion} onChange={e=>setDesktopSettings(v=>({...v,reduceMotion:e.target.checked}))}/></label><label><span><b>Reminder notices</b><small>Allow in-app reminder prompts while Zekify is running.</small></span><input type="checkbox" checked={desktopSettings.reminderNotices} onChange={e=>setDesktopSettings(v=>({...v,reminderNotices:e.target.checked}))}/></label><p>Settings are saved on this device.</p></div>:desktopPanel==="updates"?<div className="desktop-release-list">{releaseHistory.length?releaseHistory.filter(r=>!r.draft).map(r=><article key={r.id}><b>{r.tag_name}</b><small>{r.published_at?new Date(r.published_at).toLocaleDateString():"Unpublished"}</small><p>{String(r.body||"No release notes provided.").slice(0,900)}</p></article>):<p>Release history is unavailable. Check your connection and reopen this panel.</p>}</div>:<div className="desktop-tools"><article><HardDrive size={20}/><div><b>Data usage</b><p>{(usageBytes/1024/1024).toFixed(2)} MB tracked by Zekify since tracking began. This counts browser-reported app resource transfers, not all device network traffic.</p><button onClick={()=>{setUsageBytes(0);localStorage.setItem("zekify.desktop.usageBytes","0");}}>Reset counter</button></div></article><article><Gauge size={20}/><div><b>Network speed test</b><p>{speedTest.status}{speedTest.ping!==undefined?" · "+speedTest.ping+" ms ping · "+speedTest.download+" Mbps down · "+speedTest.upload+" Mbps up":""}</p><button onClick={()=>void runDesktopSpeedTest()} disabled={speedTest.status==="Testing connection…"}>Run speed test</button></div></article><article><Bug size={20}/><div><b>Report a bug</b><p>Prepare a report with app version and device details.</p><button onClick={()=>void openDesktopBugReport()}>Create bug report</button></div></article><article><Share2 size={20}/><div><b>Share Zekify</b><p>Share the official latest-release page.</p><button onClick={()=>void shareDesktopApp()}>Share app</button></div></article><article><Bell size={20}/><div><b>Match notifications</b><p>Desktop reminders notify while Zekify is running. Scheduled alerts while the app is fully closed are not supported yet.</p><button onClick={async()=>{if("Notification" in window){const permission=await Notification.requestPermission();setReminderMessage(permission==="granted"?"Desktop notifications enabled.":"Desktop notifications were not enabled.");}else setReminderMessage("Desktop notifications are unavailable in this runtime.");}}>Enable notifications</button></div></article><article><Bell size={20}/><div><b>Updates & announcements</b><p>Subscribe to Zekify release notes and important service notices.</p><input type="email" value={updatesEmailInput} onChange={e=>setUpdatesEmailInput(e.target.value)} placeholder="Email address" aria-label="Updates subscription email"/><p>{updatesStatus}</p><div className="desktop-update-buttons"><button disabled={updatesBusy} onClick={()=>void manageUpdatesSubscription("subscribe")}>Subscribe</button><button disabled={updatesBusy||!updatesEmail} onClick={()=>void manageUpdatesSubscription("status")}>Check status</button><button disabled={updatesBusy||!updatesEmail} onClick={()=>void manageUpdatesSubscription("unsubscribe")}>Unsubscribe</button></div></div></article></div>}</section></div>}
  {menuOpen&&<div className="menu-overlay" onClick={()=>setMenuOpen(false)}><aside className="menu-drawer" onClick={e=>e.stopPropagation()}><div className="drawer-head"><div className="brand"><img className="brand-logo" src={zekifyLogo} alt="Zekify" /><span>ZEKIFY</span></div><button className="close-menu" aria-label="Close menu" onClick={()=>setMenuOpen(false)}>×</button></div><div className="owner-card"><span className="eyebrow">THE CREATOR</span><h2>Developed by<br/><em>TITUS LACZEK</em></h2><p>Made for the game. Built with passion.</p></div><div className="social-links"><a href="https://x.com/iam_czek" target="_blank" rel="noreferrer"><span><BrandIcon kind="x"/></span> X / Twitter <b>↗</b></a><a href="https://www.tiktok.com/@iamczek" target="_blank" rel="noreferrer"><span><BrandIcon kind="tiktok"/></span> TikTok <b>↗</b></a><a href="https://www.instagram.com/iamczek" target="_blank" rel="noreferrer"><span><BrandIcon kind="instagram"/></span> Instagram <b>↗</b></a><a href="mailto:laczekrsa@proton.me"><span><BrandIcon kind="mail"/></span> Email <b>↗</b></a></div>{isDesktop&&<div className="desktop-menu-actions"><button onClick={()=>{setMenuOpen(false);setDesktopPanel("settings");}}>Settings</button><button onClick={async()=>{setMenuOpen(false);try{const r=await fetch("https://api.github.com/repos/iamcz3k/zekify/releases?per_page=100");if(!r.ok)throw new Error();setReleaseHistory(await r.json());}catch{setReleaseHistory([]);}setDesktopPanel("updates");}}>Update history</button><button onClick={async()=>{setMenuOpen(false);const old=await WebviewWindow.getByLabel("zekify-livescore");if(old){await old.setFocus();return;}new WebviewWindow("zekify-livescore",{url:"https://www.livescore.com/en/",title:"Zekify LiveScore",width:1280,height:850,minWidth:900,minHeight:600});}}>Open LiveScore</button><button onClick={()=>{setMenuOpen(false);setDesktopPanel("tools");}}>App tools</button></div>}<p className="drawer-foot">ZEKIFY · FOOTBALL EVERYWHERE</p></aside></div>}
  {selected&&!playing?<section className="detail-page">
   <button className="back" onClick={backToMatches}><ArrowLeft size={16}/> Back to matches</button>
   <div className="detail-hero"><span className="eyebrow">{detail?.league??selected.league??"FOOTBALL"}</span><div className="detail-teams"><div><TeamBadge team={home} size="large"/><strong>{home?.name??selected.title??"Home"}</strong></div><span className="detail-vs">VS</span><div><TeamBadge team={away} size="large"/><strong>{away?.name??"Away"}</strong></div></div><p>{localTime(detail?.date??selected.date)}</p><span className={selected.status==="live"?"detail-status live":"detail-status"}>{selected.status==="live"?"LIVE NOW":"UPCOMING FIXTURE"}</span></div>
   <div className="detail-player-preview"><div className="preview-screen"><div className="preview-matchup"><TeamBadge team={home} size="large"/><span>VS</span><TeamBadge team={away} size="large"/></div><button className="preview-play" disabled={!detail?.sources?.length} onClick={()=>void startPlayer()} aria-label="Play match"><Play size={25} fill="currentColor"/></button><span className="preview-label">{detail?.sources?.length ? "LIVE STREAM READY" : "PREPARING STREAM"}</span></div><div className="preview-footer"><span>{sources.length} available source{sources.length===1?"":"s"}</span><button disabled={!detail?.sources?.length} onClick={()=>void startPlayer()}>Watch match <Play size={14} fill="currentColor"/></button></div></div>
   {isDesktop&&selected.status==="upcoming"&&<button className="desktop-reminder-button" onClick={()=>{if(!selected.date){setReminderMessage("Kickoff time is not available for this match.");return;}if(reminders.some(r=>r.id===selected.id)){setReminders(v=>v.filter(r=>r.id!==selected.id));setReminderMessage("Reminder removed.");}else{const title=(home?.name??"Home")+" vs "+(away?.name??"Away");setReminders(v=>[...v.filter(r=>r.id!==selected.id),{id:selected.id,title,date:selected.date!}]);setReminderMessage("Reminder saved for "+localTime(selected.date)+".");}}}>{reminders.some(r=>r.id===selected.id)?"Remove reminder":"Remind me 15 minutes before"}</button>}
   <div className="detail-info"><h2>Match details</h2><p>{detail?.title??selected.title??"Football match"}</p><div className="detail-meta"><span>Competition</span><b>{detail?.league??selected.league??"Football"}</b></div><div className="detail-meta"><span>Stream sources</span><b>{sources.length||"Checking…"}</b></div>{streamError&&<p className="hint">{streamError}</p>}</div>
  </section>:playing?<section className={"player-page immersive-player "+(fillMode?"fill-video":"fit-video")} onClick={()=>setControlsVisible(v=>!v)} onTouchStart={e=>{const t=e.touches[0];gestureStart.current={x:t.clientX,y:t.clientY};}} onTouchEnd={e=>{const start=gestureStart.current;if(!start)return;gestureStart.current=null;const t=e.changedTouches[0];const dx=t.clientX-start.x,dy=t.clientY-start.y;if(Math.abs(dy)<36||Math.abs(dy)<Math.abs(dx)*1.15)return;const increase=dy<0;const rect=e.currentTarget.getBoundingClientRect();if(start.x<rect.left+rect.width/2){const next=Math.max(0.05,Math.min(1,brightness+(increase?0.08:-0.08)));setBrightness(next);setGestureOverlay("brightness");window.setTimeout(()=>setGestureOverlay(null),1000);}else{const next=Math.max(0,Math.min(1,volume+(increase?0.08:-0.08)));setVolume(next);if(videoRef.current)videoRef.current.volume=next;setGestureOverlay("volume");window.setTimeout(()=>setGestureOverlay(null),1000);}}}>
   <div className="video-wrap" ref={videoWrap}><video ref={videoRef} id="zekify-player" playsInline autoPlay onPlay={()=>setIsPaused(false)} onPause={()=>setIsPaused(true)}/>{!isPaused&&<button className="video-tap-layer" aria-label="Show player controls" onClick={e=>{e.stopPropagation();setControlsVisible(v=>!v);}}/>}</div>
   {controlsVisible&&<div className="immersive-controls" onClick={e=>e.stopPropagation()}><button onClick={()=>void exitPlayer()} aria-label="Back to match details"><ArrowLeft size={17}/> Back</button><div className="immersive-actions"><button onClick={togglePlayback} aria-label={isPaused?"Play":"Pause"}>{isPaused?<Play size={17}/>:<Pause size={17}/>}</button><button className={!fillMode?"selected":""} onClick={()=>setFillMode(v=>!v)}>{fillMode?"Fit":"Fill"}</button><button onClick={()=>{setSourceIndex((sourceIndex+1)%Math.max(1,sources.length));setRetry(v=>v+1);}} disabled={sources.length<2}>Source {sourceIndex+1}/{sources.length}</button><button onClick={()=>void togglePictureInPicture()} aria-label="Floating player"><PictureInPicture2 size={17}/></button><button onClick={()=>void toggleFullscreen()} aria-label="Toggle fullscreen"><Expand size={17}/></button></div></div>}
   {gestureOverlay&&<div className="gesture-indicator" onClick={e=>e.stopPropagation()}>{gestureOverlay==="brightness"?<Sun size={22}/>:<Volume2 size={22}/>}<strong>{Math.round((gestureOverlay==="brightness"?brightness:volume)*100)}%</strong><div className="gesture-track"><span style={{width:((gestureOverlay==="brightness"?brightness:volume)*100)+"%"}}/></div></div>}
   {streamError&&<div className="immersive-error" onClick={e=>e.stopPropagation()}>{streamError}<button onClick={()=>{setRetry(v=>v+1);setStreamError("");}}>Retry</button></div>}
   {sources.length>1&&controlsVisible&&<div className="immersive-source-list" onClick={e=>e.stopPropagation()}>{sources.map((s,i)=><button key={s.id??i} className={i===sourceIndex?"active":""} onClick={()=>{setSourceIndex(i);setRetry(v=>v+1);setStreamError("");}}>{s.source||"Source "+(i+1)}{s.hd?" · HD":""}</button>)}</div>}
  </section>:<>
   <section className="matches-section"><div className="section-head"><div><span className="eyebrow">THE ACTION</span><h2>Matches</h2></div><button className="refresh" onClick={()=>void load()}><RefreshCw size={15}/> Refresh</button></div>
    <div className="tabs"><button className={tab==="live"?"active":""} onClick={()=>setTab("live")}>● Live</button><button className={tab==="upcoming"?"active":""} onClick={()=>setTab("upcoming")}>Upcoming</button></div>
    <label className="match-search"><span>⌕</span><input type="search" value={searchQuery} onChange={e=>setSearchQuery(e.target.value)} placeholder="Search teams, matches or leagues" aria-label="Search matches"/></label>
    <div className="league-tabs" aria-label="Filter matches by league">{leagues.map(league=><button key={league} className={leagueFilter===league?"active":""} onClick={()=>setLeagueFilter(league)}>{league}</button>)}</div>
    {cacheNotice&&<div className="cache-notice">Showing the last saved match data. Refresh when you are back online.</div>}
    {loading?<div className="state">Loading {SPORTS.find(s=>s[0]===selectedSport)?.[1].toLowerCase()??"sports"}…</div>:error?<div className="state error">{error}<button onClick={()=>void load()}>Try again</button></div>:visible.length===0?<div className="state">No {tab} matches match your filters right now.</div>:<div className="match-list">{visible.map(m=><button className="match-card" key={m.id} onClick={()=>void openMatch(m)}>
     <div className="match-meta"><span>{m.league||"Football"}</span>{m.status==="live"?<b className="live-label">LIVE</b>:<time>{localTime(m.date)}</time>}</div>
     <div className="teams"><div className="team"><TeamBadge team={m.teams?.home}/><strong>{m.teams?.home?.name??m.title??"Home"}</strong></div><span className="versus">VS</span><div className="team away"><TeamBadge team={m.teams?.away}/><strong>{m.teams?.away?.name??"Away"}</strong></div></div>
     <div className="card-footer"><span>{m.status==="live"?"Match details":"Match details"}</span><span>→</span></div>
    </button>)}</div>}
   </section>
  </>}
  {!playing&&<footer><img className="footer-brand-logo" src={zekifyLogo} alt="" /> ZEKIFY <span>·</span> MADE FOR THE GAME</footer>}
 </main>;
}
