# Dragon Play — filmes, séries e animes

App Android nativo (Kotlin) para **celular e TV box**, tema preto e vermelho, com:

- Interface com **barra lateral de navegação** (TV box/tablet) e faixa horizontal no celular
- Seção **CONTINUAR ASSISTINDO** com cards horizontais e barra de progresso
- Seção **MAIS ASSOCIADOS** por tipo, priorizando favoritos e títulos grátis
- Menu **de filmes, séries e animes**: **Início, Continuar, Filmes, Séries, Animes, Loja, Favoritos, Minha mídia**
- **Loja de extensões**: pacotes de catálogo que instalam/desinstalam conteúdo na hora
- Player **ExoPlayer/Media3** com MP4, HLS (`.m3u8`), DASH e arquivos locais
- Busca, favoritos, **histórico “Continuar assistindo”** com barra de progresso
- Capas reais via Internet Archive, iTunes Search, AniList e favicons de sites, com cache em memória e disco
- **Sincronização automática** do catálogo público (`catalog.json` neste repo)
- Adicionar link direto, arquivo do aparelho (SAF) ou página oficial
- Navegação por **controle remoto/DPAD** na TV box e toque no celular
- APK universal: Android 5.0+ (minSdk 21), target 34

## Loja de extensões

O índice fica em `extensions.json` e os pacotes em `extensions/`. Cada pacote é um JSON
com itens `movie`/`series`/`anime`. Na tela **LOJA** você instala, remove e atualiza o índice;
os itens instalados entram na biblioteca na hora.

- `cinema-livre` — filmes abertos da Blender e domínio público
- `streams-hls` — fluxos HLS públicos
- `canais-gratis` — Tubi, Pluto TV e Plex
- `animes-gratis` — Crunchyroll, RetroCrush, Tubi, Pluto TV, Muse Asia e Ani-One
- `archive-classicos` — coleções do Internet Archive

## Fontes

O catálogo embutido usa apenas conteúdo legal:

- Filmes abertos da Blender Foundation (CC-BY) e cinema em domínio público
- Links oficiais de serviços gratuitos com anúncios (Tubi, Pluto TV, Plex)
- Streams HLS públicos de demonstração para séries
- Canais e catálogos oficiais de anime (Crunchyroll, RetroCrush, Muse Asia, Ani-One) que abrem no navegador

O app **não** embute torrent, indexador ou scraper de sites piratas. Você pode adicionar
seus próprios links/arquivos em **+ ADICIONAR**.

## Instalar no celular

1. Copie `DragonPlay-1.7.0.apk` para o aparelho.
2. Permita “instalar de fontes desconhecidas” para o gerenciador de arquivos.
3. Abra o APK e instale.

## Instalar na TV box

1. Ative “Fontes desconhecidas” nas configurações de segurança.
2. Use o app **Downloader** (AFTV) ou um pendrive para abrir o APK.
3. O app aparece no launcher de TV (categoria Leanback) e responde ao controle remoto.

## Compilar

Requisitos: JDK 17+, Android SDK 34, Android Studio ou Gradle 8.9.

```bat
gradlew.bat assembleDebug
gradlew.bat assembleRelease
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`

### Assinar release

```bat
keytool -genkeypair -keystore dragonplay.keystore -alias dragonplay ^
  -keyalg RSA -keysize 2048 -validity 10000 -storepass dragonplay123 -keypass dragonplay123 ^
  -dname "CN=Dragon Play, OU=Dragon, O=Dragon, L=BR, ST=BR, C=BR"

zipalign -f -p 4 app\build\outputs\apk\release\app-release-unsigned.apk DragonPlay-1.7.0.apk
apksigner sign --ks dragonplay.keystore --ks-pass pass:dragonplay123 ^
  --key-pass pass:dragonplay123 --out DragonPlay-1.7.0.apk DragonPlay-1.7.0.apk
```

Guarde o `dragonplay.keystore`: sem ele você não consegue atualizar o app instalado.

## Estrutura

- `app/src/main/java/com/dragon/play/MainActivity.kt` — shell com barra lateral, continuar assistindo, associados, busca e adicionar
- `CardAdapter.kt` — cards com capa, progresso e foco para TV
- `StoreActivity.kt` — loja de extensões (instalar/remover/atualizar)
- `ExtAdapter.kt` — cards da loja
- `Extensions.kt` — índice, instalação e itens das extensões
- `PlayerActivity.kt` — player Media3 com retomada
- `Catalog.kt` — catálogo, favoritos, progresso, histórico e itens locais
- `CoverLoader.kt` — capas reais (Archive/iTunes/favicon) + `RemoteCatalog`
- `app/src/main/assets/catalog.json` — catálogo embutido
- `app/src/main/assets/networks.json` — coleções de canais
- `app/src/main/assets/free_catalog.json` — catálogo grátis embutido
- `app/src/main/assets/animes.json` — animes oficiais embutidos
- `app/src/main/assets/extensions.json` — índice da loja (fallback offline)
- `extensions.json` + `extensions/` (raiz) — índice e pacotes publicados no GitHub
- `catalog.json` (raiz) — catálogo remoto sincronizado pelo app
- `res/layout/` — telas e diálogos

## Como um serviço tipo PHYND funciona

PHYND é cloud gaming com anúncios: o jogo roda em servidor com GPU, o vídeo vai por
streaming de baixa latência e o controle volta pelo mesmo canal. Para replicar em escala:

1. **Servidores GPU** com instâncias de jogo e isolamento por sessão.
2. **Streaming WebRTC** (vídeo H.264/AV1 + áudio) com filas adaptativas.
3. **Canal de entrada** WebSocket/DataChannel para gamepad, teclado e toque.
4. **Catálogo + sessões** (fila, tempo de jogo, perfis, cloud save).
5. **Monetização** por anúncio não intrusivo entre sessões.
6. **Apps de TV/celular** — o Dragon Play cobre o lado cliente de mídia; o Dragon Cloud
   (projeto separado) cobre o streaming do PC.

Rodar isso de graça em escala exige receita de anúncio ou hardware próprio; o caminho
caseiro é o Dragon Cloud transmitindo o seu PC para os amigos.
