# Tsumugi Server

O servidor pessoal usa Kotlin, Netty, Room com SQLite e os mecanismos de catálogo do Tsumugi. Ele serve a interface web, a API e as notificações WebSocket na mesma porta. Não é necessário publicar o site para testar. A porta padrão é 8080 e o endereço inicial é http://127.0.0.1:8080.

## Windows portátil

Extraia o ZIP inteiro. Mantenha as pastas `app` e `runtime` junto aos executáveis. Escolha um modo de cada vez.

- **Usar a biblioteca e as fontes do PC**. Abra `Tsumugi.exe`, entre em Configurações, ligue Tsumugi Server, copie a chave e clique em Abrir no navegador. O serviço termina quando você o desliga ou fecha o aplicativo.
- **Usar uma biblioteca independente**. Abra `TsumugiServer.exe` e mantenha o console aberto. Copie a chave temporária indicada e abra o endereço mostrado. Use Ctrl+C para parar. Os dados ficam em `%USERPROFILE%\.tsumugi-server`. A chave muda a cada inicialização, exceto se definida no ambiente.

Em ambos os casos, abra **Configurações → Tsumugi Server** na página, cole a chave e clique em **Conectar**. A chave fica em memória até recarregar ou desconectar. Use **Buscar nas fontes**, escolha o catálogo, procure um título e adicione-o à biblioteca do servidor. Depois abra o título para consultar as opções de reprodução ou leitura. A coleção do navegador reaparece ao desconectar. Os arquivos locais do navegador não são enviados ao servidor.

## Fontes

- Cinemeta, AniList e Jikan oferecem pesquisa de metadados. Um resultado não garante a disponibilidade de vídeo ou capítulos.
- O modo integrado usa os addons Stremio HTTPS habilitados no desktop. O modo independente também aceita uma URL HTTPS de manifesto por linha no arquivo `addons.txt` dentro da pasta de dados do servidor. Reinicie após editar. Fontes que oferecem apenas streams não retornam resultados próprios de busca. Para elas, use Cinemeta e abra o filme ou episódio pelo ID IMDb.
- Para APK, JAR e Nuvio JS, instale e habilite fontes confiáveis no desktop, marque a opção de extensões antes de ligar o servidor e use o modo integrado. APK e JAR habilitados podem aparecer no seletor de fontes. Nuvio complementa a consulta de vídeos por identificador. Nem todas as extensões funcionam na JVM. O navegador não instala pacotes.
- O processo auxiliar é separado, mas herda os privilégios da conta do sistema. Isso não constitui uma sandbox de segurança. O próprio desktop continua a carregar as extensões configuradas pelo usuário. Mantenha código externo desligado se não conhecer sua procedência.
- A mídia é solicitada diretamente pelo navegador. Links que exigem cabeçalhos especiais, cookies do provedor, decodificação própria ou formatos não suportados podem falhar. Não há proxy genérico de mídia, torrents, transmissão dos arquivos privados do PC ou conversão de vídeo.

## Configuração do processo

| Variável | Uso |
| --- | --- |
| TSUMUGI_HOST | Interface de escuta. Padrão 127.0.0.1 |
| TSUMUGI_PORT | Porta TCP. Padrão 8080 |
| TSUMUGI_TOKEN | Chave privada com 32 a 128 letras, dígitos, hífens ou sublinhados. Obrigatória fora de 127.0.0.1 |
| TSUMUGI_ORIGINS | Origens HTTPS autorizadas separadas por vírgula, sem barra final ou caminho |
| TSUMUGI_DATA | Diretório de dados do modo independente. Não abra a mesma base com dois processos |
| TSUMUGI_STREMIO | URLs HTTPS de manifestos separadas por vírgula |
| TSUMUGI_TRUSTED_EXTENSIONS | Valor 1 habilita a opção de código externo para um perfil já configurado. Padrão desligado |

Use uma chave aleatória. Por exemplo, no PowerShell 7, execute `$env:TSUMUGI_TOKEN = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))` antes de iniciar o processo. Não inclua segredos, arquivos de dados ou URLs privadas no Git.

## Rede e acesso remoto

Uma única chave dá acesso ao acervo inteiro, à inclusão de favoritos e à atualização de progresso. O serviço é de uso pessoal. Não há perfis independentes por visitante ou TLS embutido. Não exponha a porta HTTP diretamente à Internet. Prefira rede privada ou proxy reverso com HTTPS, limites de requisições e suporte a WebSocket para `/api/events`. Mantenha a porta do processo restrita ao loopback quando o proxy estiver no mesmo host. Revise e atualize dependências antes de qualquer implantação pública.

Exemplo de proxy Caddy, com domínio e certificado sob sua administração:

```caddyfile
biblioteca.exemplo.com {
    reverse_proxy 127.0.0.1:8080
}
```

Para esse exemplo, configure `TSUMUGI_ORIGINS=https://biblioteca.exemplo.com`. Se usar o site do GitHub Pages, acrescente também a origem exata do site, por exemplo `https://usuario.github.io`, e informe o endereço HTTPS do servidor na tela de conexão. A autorização é por origem, compartilhada por projetos do mesmo domínio. Prefira uma origem dedicada. Não use chaves em URLs. O navegador pode restringir o acesso a servidores locais a partir de sites públicos.

## Compilação e testes

Com o ambiente Gradle do projeto e JDK 17 disponível, execute na raiz:

```powershell
.\gradlew.bat :server:test :shared:desktopTest :desktop:test :server:distZip
.\gradlew.bat :server:run
```

O ZIP Gradle inclui scripts para Windows e Unix e os JARs necessários. Exige Java 17. O executável Windows portátil já inclui o runtime. Para recriar o pacote portátil em Windows com JDK 17, execute `./server/package-windows.ps1` no PowerShell. Gere distribuições no sistema de destino por causa das bibliotecas nativas. O código usa Netty diretamente, sem Ktor.

Para Docker, gere primeiro a distribuição em Linux. Configure uma chave forte na variável TSUMUGI_TOKEN do host.

```sh
./gradlew :server:installDist
docker build -f server/Dockerfile -t tsumugi-server .
docker run --rm -p 127.0.0.1:8080:8080 -e TSUMUGI_TOKEN -e TSUMUGI_ORIGINS -v tsumugi-data:/data tsumugi-server
```

## API

As rotas HTTP usam POST com JSON e `Authorization: Bearer <chave>`. Envie um objeto vazio para `/api/status`, `/api/sources` e `/api/library`. A busca em `/api/search` recebe `source` e `query`. O identificador temporário `ticket` do resultado permite chamar `/api/favorite` e `/api/units`. Use o ticket da unidade em `/api/play` e `/api/progress`, adicionando `position` e `duration` nesta última. O leitor usa índices a partir de zero e o vídeo usa segundos. Após reiniciar, consulte a biblioteca novamente. O WebSocket recebe a chave como primeira mensagem, confirma com `ready` e notifica alterações com `changed`.
