# Tsumugi Web

Biblioteca pessoal em português para filmes, séries, animes e mangás. A interface funciona sem servidor de aplicação, instalação de dependências ou etapa de compilação. A biblioteca começa vazia até você adicionar títulos, importar um backup ou buscar nas fontes configuradas.

## Publicação no GitHub Pages

1. Crie um repositório dedicado à versão web, por exemplo `tsumugi-web`.
2. Envie o conteúdo desta pasta para a raiz da branch `main`. O arquivo `index.html` deve estar na raiz. Se recebeu um ZIP, extraia antes de enviar.
3. Em **Settings → Pages → Build and deployment**, selecione **Deploy from a branch**, escolha **main** e **/(root)** e salve.
4. Abra o endereço exibido em **Settings → Pages** depois da implantação.

Não envie backups, mídia pessoal, arquivos de assinatura ou dados do projeto Android. O conteúdo do site publicado poderá ser acessado por visitantes. Cada navegador mantém seu próprio acervo.

## Navegação

- **Início** reúne os títulos em andamento, planejados, pausados e concluídos. O destaque prioriza a retomada da leitura ou reprodução.
- **Biblioteca** filtra por mídia, status e arquivos locais.
- **Explorar** abre por padrão quando o acervo está vazio. Cada categoria tem suas próprias fileiras. A descoberta remove repetições por identificador, vínculo MyAnimeList e nome de franquia. Títulos salvos perdem prioridade. A busca explícita permite encontrar partes e temporadas diferentes. As recomendações locais usam os gêneros dos títulos adicionados pelo Explorar.
- **Recentes** reúne histórico, itens adicionados e atualizações. Em Atualizações, use Verificar agora. A primeira consulta registra os identificadores das unidades em IndexedDB. As próximas comparam as listas das extensões Web ativas. Alterações de URL podem ser reconhecidas como unidades novas. Não há consulta com o site fechado.
- **Configurações** permite ordenar e ativar fontes por tipo, escolher catálogos, ocultar gêneros, mudar o tema, definir velocidade e direção das setas de leitura e gerenciar backups. O backup da biblioteca não inclui preferências, configurações privadas de fontes, verificações de capítulos ou anexos locais.

A opção de catálogos Stremio em Explorar começa desativada. Ao ativá-la, os manifestos habilitados passam a receber consultas de descoberta e busca. As paletas claro e escuro são baseadas em TsumugiTheme.kt. O modo Sistema acompanha a preferência de cores do aparelho.

## Uso

Abra `index.html` para experimentar. Para testar a instalação em um subdiretório, sirva a pasta por HTTP local. O cache offline é registrado em HTTPS. Quando alterar os recursos publicados, incremente o sufixo da variável `version` em `sw.js` e atualize a lista de recursos. Feche as abas antigas e abra o site novamente para ativar o novo cache.

- **Adicionar** permite cadastrar metadados e anexar um vídeo compatível com o navegador ou uma sequência de páginas JPEG, PNG, WebP ou AVIF. As páginas são ordenadas pelo nome do arquivo.
- Use as setas do teclado ou um gesto horizontal no leitor. Use a tecla `/` para buscar.
- **Configurações** permite importar títulos e progresso de um JSON do Tsumugi (Android ou PC, esquema até 4) ou de outra instalação web. IDs já cadastrados são mantidos. As URLs HTTPS das capas podem gerar requisições para outros sites. Importe apenas backups de confiança.
- A exportação JSON web inclui metadados e progresso. Não inclui arquivos anexados. Restaure esse JSON apenas na versão web. Guarde os arquivos originais separadamente.
- O site usa localStorage e IndexedDB. Mudar de endereço, navegador ou aparelho pode exigir nova importação. Limpar o armazenamento do site ou encerrar uma sessão privada pode remover os dados. Não há sincronização com contas ou servidor.

## Fontes pelo navegador

A aba **Explorar** usa metadados do Cinemeta com IDs e notas do IMDb, AniList e MyAnimeList via Jikan. As buscas são enviadas aos catálogos correspondentes à categoria selecionada. As imagens vêm desses serviços. Se o Jikan falhar, as listas de populares usam o AniList com links para o MyAnimeList. A edição pública começa sem extensões de reprodução ou leitura. Em **Fontes**, adicione uma extensão JSON ou informe um manifesto Stremio HTTPS de confiança. O navegador mantém a configuração localmente. A importação de um backup preserva títulos e progresso, inclusive quando o adaptador original está ausente.

Um manifesto pode oferecer catálogo, metadados ou reprodução. Para listar episódios de séries com ID IMDb, adicione um manifesto que ofereça o recurso `meta`. Para assistir, adicione um que ofereça `stream`. O navegador precisa aceitar o formato e conseguir acessar a mídia. Os manifestos exigem acesso direto por CORS.

## Extensões web

1. Em **Fontes → Extensões web**, escolha um arquivo ou cole a URL HTTPS de uma extensão ou índice JSON. Um índice pode ser uma lista de fontes ou de objetos com `name` e `web`, `manifest`, `apk`, `jar` ou `url`. Links relativos exigem um índice remoto. Nomes de APK sem pasta são procurados em `apk/`.
2. Revise o domínio, as regras e eventuais campos ausentes. Instale, volte à busca e selecione o novo catálogo. A validação estrutural não testa o site.
3. Salve o resultado na biblioteca e abra seus detalhes. Selecione o capítulo ou episódio para ler ou assistir. O progresso fica neste navegador.
4. Use **Atualizar** para reabrir o endereço original, escolher a versão e confirmar a substituição. Para arquivos locais, importe outra vez. A mesma origem e o mesmo `id` identificam a fonte. Versões anteriores são recusadas. Em **Ver JSON**, exporte as regras separadamente do backup da biblioteca.

### Restaurar as fontes de um backup Android ou PC

Em **Fontes → Extensões web → Escolher JSON, APK ou JAR**, selecione o arquivo de backup do Tsumugi. A tela lista os repositórios, pacotes de parsers e manifestos Stremio ativos. Use **Localizar pacotes** para consultar o índice e exibir somente as extensões ativadas no backup. O catálogo aceita JSON v1/v2 e Protobuf `index.pb`, inclusive GZIP, com redirecionamentos de índices limitados. Confirme cada instalação ou conversão. Se a extensão tiver várias linguagens, revise a regra correspondente ao idioma desejado.

O backup contém referências e metadados, sem os APKs instalados. O índice atual pode oferecer outra versão. Nenhum aplicativo Android é instalado e nenhuma extensão é executada durante a análise. O código estático do APK pode gerar regras parciais ou nenhuma regra, e a validação no editor ainda não comprova que o site funciona.

No projeto completo, execute `node tools/extensions/audit.cjs caminho-do-backup.json pasta-do-relatorio` com Node 22 ou posterior para verificar os manifestos, consultar os índices e analisar os APKs ativos em lote. Requer acesso à rede. O relatório distingue erros de rede, pacotes não encontrados e rascunhos gerados. Nenhuma consulta de mídia é feita. Os rascunhos precisam de revisão e teste funcional no navegador. Guarde esse relatório e os rascunhos em uma pasta privada.

### Exemplo de formato .tsumugi.json

O domínio é ilustrativo. Substitua-o e ajuste as regras ao site de destino.

```json
{
  "id": "exemplo",
  "name": "Exemplo",
  "version": 1,
  "type": "manga",
  "baseUrl": "https://example.org/",
  "search": {
    "path": "/search?q={query}",
    "selector": ".manga-card",
    "title": ".title",
    "link": "a@href",
    "cover": "img@src"
  },
  "chapters": {"selector": "a.chapter-item"},
  "pages": {"selector": ".reader img@src"}
}
```

Cada etapa aceita HTML estático com CSS ou `"format": "json"`. Para JSON, use caminhos separados por ponto e `.` para o próprio valor. Exemplo de busca em uma lista de objetos com título e URL relativa, `{"format":"json","path":"/api?q={query}","selector":"data.results","title":"name","link":"url"}`. Para páginas em uma lista de URLs, use `{"format":"json","selector":"images"}`. Os tipos aceitos são `manga`, `anime`, `series` e `movie`. Filmes podem omitir `chapters`. Para vídeos, `pages` lista opções de reprodução.

Em regras JSON, use `linkTemplate` quando a API devolver um identificador. O modelo `/series/{id}` codifica o valor como componente da URL e mantém a origem da fonte. O campo `coverTemplate` monta a capa. Em capítulos, `externalTemplate` define a página alternativa HTTPS. Em mídia, `filterField` e `filterValue` selecionam registros por igualdade de texto, `fallbackUrl` indica o campo alternativo e `directVideo` com valor `"true"` seleciona links MP4, WebM ou M3U8. Confira os domínios antes de ativar uma regra.

O analisador procura arquivos `tsumugi.json` e `*.tsumugi.json`, constantes e métodos que retornam texto literal em classes Java ou DEX. Exemplos incluem `getBaseUrl`, `searchMangaSelector`, `chapterListSelector` e `pageListSelector`. Uma classe pode gerar um rascunho parcial. Lógica dinâmica, herança, autenticação e código ofuscado podem impedir a conversão. O limite por pacote é 24 MiB e por JSON avulso é 4 MiB. No projeto completo, use Node 22 ou posterior e `node tools/extensions/convert.cjs arquivo.jar` para gerar rascunhos no diretório atual.

Use apenas fontes confiáveis. A busca e os capítulos usam HTTPS na origem declarada, sem redirecionamentos. Capas e mídias podem vir de outros domínios. Em **Proxy opcional para CORS**, você pode configurar seu próprio Cloudflare Worker conforme o guia em `worker/README.md` no projeto completo. O proxy só atende às extensões web e recebe as URLs das consultas quando a conexão direta falha. Ele não retransmite o vídeo nem as imagens do leitor.

## Escopo do modo independente

Esta versão não executa extensões Android, JAR ou scripts remotos. Não oferece leitura de CBZ, fila de downloads, sincronização ou reprodução de formatos sem suporte nativo no navegador.

## Licença

Distribuído sob a GNU GPL v3. Consulte [LICENSE.txt](LICENSE.txt).
