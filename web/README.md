# VideoFusion PRO — versão web inicial

Interface PWA em português, responsiva, com processamento local usando FFmpeg.wasm.

## Funcionalidades desta primeira versão
- Seleção de vários vídeos pelo dispositivo.
- Juntar sem cortar ou remover um tempo inicial configurável de cada clipe.
- Normalização para 480p, 720p ou 1080p.
- Música de fundo opcional.
- Download do MP4 final.
- Não envia os vídeos para um servidor.

## Teste local
Sirva a pasta `web` por HTTP (não abra o HTML via `file://`). Exemplo:

```bash
python3 -m http.server 8080
```

Acesse `http://localhost:8080/web/` a partir da raiz do repositório.

## Publicação
A pasta `web/` pode ser publicada como site estático em GitHub Pages, Cloudflare Pages ou Netlify. O site usa módulos FFmpeg.wasm servidos por CDN; a primeira abertura precisa de internet para baixar o mecanismo de processamento.

## Limitações conhecidas
- FFmpeg.wasm consome bastante memória e pode ser lento em celulares; comece testando clipes curtos.
- O navegador pode não suportar alguns codecs/contêineres de origem.
- O áudio de cada clipe é normalizado para AAC; a música selecionada substitui a faixa de áudio original.
- Histórico persistente de exportações, autenticação e armazenamento em nuvem ainda não estão implementados.
- A interface é um protótipo funcional inicial; teste com arquivos reais antes de uso público.