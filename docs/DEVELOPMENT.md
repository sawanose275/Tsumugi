# Tsumugi — Guia de Desenvolvimento, Desempenho e Distribuição

## Medição de desempenho (Android)

O módulo opcional `benchmark` mede cinco aberturas a frio e cinco sequências de rolagem da biblioteca. Use um aparelho de teste com Android 13 ou superior e uma biblioteca local que ocupe várias telas. As tarefas de instrumentação podem reinstalar o aplicativo — evite usar uma instalação com dados pessoais.

```powershell
.\gradlew.bat -PperformanceTests :benchmark:connectedBenchmarkAndroidTest
```

Compare as versões no mesmo dispositivo, com a mesma taxa de atualização, grade e acervo. Registre a mediana de `timeToInitialDisplayMs` e os percentis 90 e 95 de `frameOverrunMs`. Os resultados ficam em `benchmark/build/outputs`.

O arquivo `app/src/main/baseline-prof.txt` contém regras iniciais manuais de abertura. A classe `GenerateProfile` coleta um perfil de abertura e rolagem para revisão. A propriedade `-PperformanceTests` habilita o acesso do profiler via shell apenas na compilação de teste.

## Roteiro de regressão funcional

| Cenário | Resultado esperado |
| --- | --- |
| Digitar uma segunda busca antes de a primeira terminar | Só aparecem resultados da consulta atual. |
| Trocar uma extensão por outra mantendo a quantidade de fontes | O catálogo usa a nova seleção. |
| Trocar de episódio e sair do player | A posição anterior continua vinculada ao episódio correto. |
| Abrir um capítulo no meio e alternar entre leitura paginada e vertical | O leitor conserva a posição sem saltar de capítulo. |
| Pausar, retomar e excluir na fila | Um arquivo tem apenas um gravador ativo. A exclusão aguarda o encerramento da tarefa. |
| Enfileirar fora do Wi-Fi com a restrição ativa (Android) | Novos downloads aguardam o Wi-Fi e são reavaliados quando a rede volta. |
| Carregar APK Mihon/Aniyomi ou `.jar` Kotatsu no PC | Conversão DEX→JAR fica em cache (`dex_jars/`) e carrega via `URLClassLoader`. |

## Verificação completa (Android + Desktop)

```powershell
.\gradlew.bat :desktop-android-compat:test :shared:desktopTest :desktop:test :app:assembleDebug :app:lintDebug
```

## Distribuição e conformidade GPLv3

Antes de publicar binários, leia [LICENSE](../LICENSE), [NOTICE.md](../NOTICE.md) e [DISCLAIMER.md](../DISCLAIMER.md).

- Para gerar o pacote de código-fonte correspondente à release:
  ```powershell
  .\gradlew.bat sourceBundle
  ```
  Verifique `build/distributions/Tsumugi-source.zip` antes de compartilhar.
- Para gerar o inventário de dependências/licenças empacotado no Android:
  ```powershell
  .\gradlew.bat :app:legalAssetsRelease
  ```
- Nunca inclua chaves de assinatura (`*.keystore`, `*.jks`), `local.properties`, `.local-test/` ou backups pessoais no repositório.
