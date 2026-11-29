import { FFmpeg } from "https://cdn.jsdelivr.net/npm/@ffmpeg/ffmpeg@0.12.10/dist/esm/index.js";
import { fetchFile, toBlobURL } from "https://cdn.jsdelivr.net/npm/@ffmpeg/util@0.12.1/dist/esm/index.js";

const $ = (id) => document.getElementById(id);
const ffmpeg = new FFmpeg();
let videos = [];
let music = null;
let ready = false;
const videoInput = $("videoInput");

function renderFiles() {
  $("fileCount").textContent = videos.length ? videos.length + (videos.length === 1 ? " vídeo" : " vídeos") : "Nenhum arquivo";
  $("fileList").innerHTML = "";
  if (!videos.length) $("fileList").innerHTML = '<div class="empty">Seus vídeos selecionados aparecerão aqui.</div>';
  videos.forEach((file, i) => {
    const row = document.createElement("div"); row.className = "file-item";
    const name = document.createElement("span"); name.textContent = (i + 1) + ". " + file.name;
    const remove = document.createElement("button"); remove.type = "button"; remove.textContent = "×"; remove.setAttribute("aria-label", "Remover " + file.name);
    remove.onclick = () => { videos.splice(i, 1); renderFiles(); };
    row.append(name, remove); $("fileList").append(row);
  });
  $("startBtn").disabled = videos.length === 0;
}
videoInput.addEventListener("change", e => { videos.push(...Array.from(e.target.files || [])); renderFiles(); videoInput.value = ""; });
$("musicInput").addEventListener("change", e => { music = e.target.files?.[0] || null; $("musicName").textContent = music ? music.name : "Nenhuma música selecionada"; });
$("mode").addEventListener("change", () => { $("secondsField").hidden = $("mode").value !== "custom"; });
const drop = $("dropzone");
drop.addEventListener("dragover", e => { e.preventDefault(); drop.classList.add("over"); });
drop.addEventListener("dragleave", () => drop.classList.remove("over"));
drop.addEventListener("drop", e => { e.preventDefault(); drop.classList.remove("over"); videos.push(...Array.from(e.dataTransfer.files || []).filter(f => f.type.startsWith("video/"))); renderFiles(); });

function progress(value, label, detail) {
  $("progressWrap").hidden = false; $("progressBar").style.width = Math.max(0, Math.min(100, value)) + "%";
  $("progressPct").textContent = Math.round(value) + "%"; $("progressLabel").textContent = label;
  if (detail) $("status").textContent = detail;
}
async function loadEngine() {
  if (ready) return;
  progress(0, "Carregando editor...", "Na primeira vez, o mecanismo de vídeo pode levar alguns instantes para baixar.");
  const base = "https://cdn.jsdelivr.net/npm/@ffmpeg/core@0.12.6/dist/umd";
  await ffmpeg.load({ coreURL: await toBlobURL(base + "/ffmpeg-core.js", "text/javascript"), wasmURL: await toBlobURL(base + "/ffmpeg-core.wasm", "application/wasm") });
  ready = true;
}
function safeName(name, fallback) { return (name || fallback).normalize("NFKD").replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 80) || fallback; }

$("startBtn").addEventListener("click", async () => {
  if (!videos.length) return;
  const btn = $("startBtn"); btn.disabled = true; $("result").hidden = true;
  try {
    await loadEngine();
    const mode = $("mode").value;
    const seconds = mode === "join" ? 0 : Math.max(0, Number($("seconds").value) || 3);
    const [w,h] = $("resolution").value.split(":");
    const outputs = [];
    ffmpeg.on("progress", ({ progress: p }) => progress(8 + Math.max(0, Math.min(1,p))*78, "Processando vídeos...", "O navegador está convertendo os clipes. Não feche esta página."));
    for (let i=0; i<videos.length; i++) {
      const file = videos[i], input = "input_" + i + "." + safeName(file.name.split(".").pop(), "mp4");
      const output = "clip_" + i + ".mp4";
      await ffmpeg.writeFile(input, await fetchFile(file));
      const args = ["-ss", String(seconds), "-i", input, "-vf", "scale=" + w + ":" + h + ":force_original_aspect_ratio=decrease,pad=" + w + ":" + h + ":(ow-iw)/2:(oh-ih)/2,fps=30,format=yuv420p", "-c:v","libx264","-preset","ultrafast","-crf","23","-c:a","aac","-ar","44100","-ac","2","-b:a","128k","-avoid_negative_ts","make_zero","-movflags","+faststart",output];
      await ffmpeg.exec(args); outputs.push(output);
      await ffmpeg.deleteFile(input);
      progress(8 + ((i+1)/videos.length)*72, "Convertendo clipe " + (i+1) + " de " + videos.length, file.name);
    }
    const list = outputs.map(n => "file '" + n + "'").join("\n");
    await ffmpeg.writeFile("concat.txt", new TextEncoder().encode(list));
    await ffmpeg.exec(["-f","concat","-safe","0","-i","concat.txt","-c","copy","joined.mp4"]);
    let finalFile = "joined.mp4";
    if (music) {
      const ext = safeName(music.name.split(".").pop(), "mp3");
      await ffmpeg.writeFile("music." + ext, await fetchFile(music));
      await ffmpeg.exec(["-i","joined.mp4","-stream_loop","-1","-i","music."+ext,"-map","0:v:0","-map","1:a:0","-c:v","copy","-c:a","aac","-shortest","final.mp4"]);
      finalFile = "final.mp4";
    }
    progress(96, "Preparando download...", "Quase pronto.");
    const data = await ffmpeg.readFile(finalFile);
    const blob = new Blob([data.buffer], {type:"video/mp4"});
    const url = URL.createObjectURL(blob);
    const link = $("downloadBtn"); link.href = url;
    const desired = safeName($("outputName").value.trim(), "videofusion-final.mp4");
    link.download = desired.toLowerCase().endsWith(".mp4") ? desired : desired + ".mp4";
    $("result").hidden = false; progress(100, "Concluído!", "Seu MP4 está pronto para baixar.");
  } catch (err) {
    console.error(err); progress(0, "Não foi possível concluir", String(err?.message || err));
    $("status").textContent = "Verifique o formato e o tamanho dos arquivos e tente novamente. Em celulares, vídeos muito grandes podem exceder a memória disponível.";
  } finally { btn.disabled = videos.length === 0; }
});
if ("serviceWorker" in navigator) window.addEventListener("load", () => navigator.serviceWorker.register("./sw.js").catch(() => {}));
renderFiles();