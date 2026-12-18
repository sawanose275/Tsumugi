# Desenvolvimento Android

## Onde fazer alterações

| Área | Local |
| --- | --- |
| Inicialização, atualização, manifesto e recursos do Android | [app/src/main](../app/src/main) |
| Entidades e definição do banco Room | [commonMain](../shared/src/commonMain/kotlin/com/tsumugi/app/data) |
| Telas, componentes e temas | [jvmSharedMain/ui](../shared/src/jvmSharedMain/kotlin/com/tsumugi/app/ui) |
| Downloads, extensões, persistência e serviços remotos | [jvmSharedMain/data](../shared/src/jvmSharedMain/kotlin/com/tsumugi/app/data) |
| Integrações específicas do Android | [androidMain](../shared/src/androidMain/kotlin/com/tsumugi/app) |
| Testes unitários | [androidUnitTest](../shared/src/androidUnitTest/kotlin/com/tsumugi/app) |
| Testes de desempenho | [benchmark](../benchmark/src/main/java/com/tsumugi/benchmark) |

O módulo `:app` empacota o aplicativo e depende de `:shared`. O Android compila também o código de `jvmSharedMain`. O plugin Room exporta os esquemas em [shared/schemas](../shared/schemas). Ao mudar a versão do banco, preserve os arquivos anteriores e inclua o novo esquema no commit da migração.

## Compilação

Use o SDK 35, Build Tools 35.0.0 e JDK 21. O Gradle Wrapper resolve o JDK do daemon indicado em gradle/gradle-daemon-jvm.properties. Configure ANDROID_HOME ou sdk.dir em local.properties.

```powershell
.\gradlew.bat :shared:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:assembleRelease sourceBundle
```

A variante release fica sem assinatura por padrão. A opção `-PuseLocalSigning` reutiliza a chave de debug do ambiente apenas para testes e compatibilidade com instalações antigas. Não distribua uma nova versão pública com uma chave de debug. Reserve uma chave exclusiva de produção para distribuição pública e mantenha uma cópia offline. Alterar a chave pode impedir a atualização de instalações antigas. Faça backup antes de qualquer migração.

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`. A tarefa `sourceBundle` grava `build/distributions/Tsumugi-source.zip`. As configurações do Git (`.gitignore` e `.gitattributes`) ficam fora do pacote. Ao adicionar módulos ou arquivos necessários para compilar, atualize a lista de inclusão em [build.gradle.kts](../build.gradle.kts).

## Desempenho

Com um dispositivo físico Android 10 ou superior conectado via ADB, execute na raiz do projeto

```powershell
.\gradlew.bat -PperformanceTests -PuseLocalSigning :benchmark:connectedBenchmarkAndroidTest
```

O módulo mede a inicialização a frio e a rolagem da biblioteca. A classe `GenerateProfile` gera um perfil de referência. Use essas opções apenas para medições locais, pois elas habilitam o manifesto de desempenho e a assinatura de debug na variante release.

## Publicações

O [fluxo Android](../.github/workflows/android.yml) compila e testa os envios à `main` e só publica a partir dela. Para enviar uma mudança de organização sem disparar o fluxo, inclua `[skip ci]` na mensagem do commit e execute os testes localmente. O código da versão é o número sequencial da execução mais dois. Preserve o histórico e o nome do arquivo do fluxo. Uma nova execução manual pela opção Run workflow gera outro número. Reexecutar a mesma execução mantém o número anterior.

Em Settings → Secrets and variables → Actions, configure os segredos do repositório antes de enviar o fluxo. Restrinja o acesso de escrita ao repositório e revise alterações do fluxo, especialmente a etapa de assinatura.

- ANDROID_KEYSTORE_BASE64 contém o arquivo de assinatura convertido para Base64. Base64 não é criptografia. Não cole o conteúdo em commits, issues ou chats.
- ANDROID_KEY_ALIAS contém o alias da chave.
- ANDROID_STORE_PASSWORD e ANDROID_KEY_PASSWORD contêm as senhas correspondentes.

Sem a chave, o fluxo guarda apenas o artefato sem assinatura por dois dias e não cria uma Release. Com a chave configurada, os outros três segredos são obrigatórios. Quando a chave e o arquivo usam a mesma senha, cadastre o mesmo valor nos dois campos de senha.

A execução usa o apksigner, verifica a assinatura e publica Tsumugi.apk e Tsumugi.apk.sha256 em uma release com tag android-N. O aplicativo consulta a release estável mais recente e ignora tags de outro formato. A verificação automática é feita ao abrir o aplicativo, com intervalo de seis horas após uma resposta válida. Em Configurações → Sobre é possível desativá-la ou consultar imediatamente. O download usa o navegador e a instalação depende do usuário.

Os avisos em segundo plano são opcionais. O WorkManager agenda verificações a cada seis horas com rede disponível, sujeitas às restrições de bateria do Android. Cada versão gera no máximo uma notificação. Ignorar uma versão suprime os avisos automáticos dela, mas a consulta manual ainda permite baixá-la.

## Dados

Não publique keystores, arquivos de configuração locais ou backups pessoais. A pasta .local-test fica fora do controle de versão. Confira o conteúdo preparado com `git diff --cached --stat` antes de publicar.
