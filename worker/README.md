# Relay opcional

Publique relay.mjs como módulo em um Cloudflare Worker próprio. Configure duas variáveis de texto e publique novamente.

- ALLOWED_ORIGIN recebe a origem exata do site, como `https://usuario.github.io`, sem barra ou nome do repositório. Todos os projetos dessa origem compartilham a autorização.
- ALLOWED_PREFIXES recebe uma lista separada por vírgulas, como `https://example.org/search,https://example.org/manga/`. A barra final libera os subcaminhos. Sem essa barra, apenas aquele caminho é aceito. A consulta pode variar.

Autorize somente endpoints públicos sob controle confiável. Evite rotas que aceitam destinos arbitrários, redes internas, domínios com DNS desconhecido e páginas privadas. A origem pode ser simulada por clientes externos. Configure limites de requisições e monitore o consumo. O relay aceita GET, ignora cookies e autorização recebidos, recusa redirecionamentos gerais e limita o corpo a 24 MiB. A única exceção é um redirecionamento de arquivo APK do GitHub Releases para seu servidor oficial de arquivos. Para analisar os APKs de um repositório confiável, autorize explicitamente o prefixo HTTPS de releases desse repositório. O destino assinado é transitório e não é registrado pelas regras do Tsumugi.

Em **Fontes → Extensões web → Proxy opcional para CORS**, salve a URL HTTPS do Worker. O navegador tentará o acesso direto primeiro. Em caso de falha de rede, o Worker poderá receber a URL completa, incluindo termos pesquisados. Não forneça chaves ou links privados. Para desativar, salve o campo vazio. A mídia continua sendo carregada diretamente.
