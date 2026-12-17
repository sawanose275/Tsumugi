# Desenvolvimento Android

O módulo `:app` empacota o aplicativo. O módulo `:shared` contém a interface, o banco Room e os serviços usados pelo Android. O código Kotlin em `jvmSharedMain` continua sendo compilado para Android. O módulo opcional `:benchmark` é habilitado com `-PperformanceTests`.

## Compilação

Use o SDK 35, Build Tools 35.0.0 e JDK 21. O Gradle Wrapper resolve o JDK do daemon indicado em gradle/gradle-daemon-jvm.properties. Configure ANDROID_HOME ou sdk.dir em local.properties.

```powershell
.\gradlew.bat :shared:testDebugUnitTest :app:assembleDebug
.\gradlew.bat :app:assembleRelease sourceBundle
```

A variante release fica sem assinatura por padrão. A opção `-PuseLocalSigning` reutiliza a chave de debug do ambiente apenas para testes e compatibilidade com instalações antigas. Não distribua uma nova versão pública com uma chave de debug. Reserve uma chave exclusiva de produção para distribuição pública e mantenha uma cópia offline. Alterar a chave pode impedir a atualização de instalações antigas. Faça backup antes de qualquer migração.

## Publicações

O fluxo Android compila e testa cada envio à main. A publicação é feita somente na main. O código da versão é o número sequencial da execução mais dois. Preserve o histórico e o nome do arquivo do fluxo. Uma nova execução manual pela opção Run workflow gera outro número. Reexecutar a mesma execução mantém o número anterior.

Em Settings → Secrets and variables → Actions, configure os segredos do repositório antes de enviar o fluxo. Restrinja o acesso de escrita ao repositório e revise alterações do fluxo, especialmente a etapa de assinatura.

- ANDROID_KEYSTORE_BASE64 contém o arquivo de assinatura convertido para Base64. Base64 não é criptografia. Não cole o conteúdo em commits, issues ou chats.
- ANDROID_KEY_ALIAS contém o alias da chave.
- ANDROID_STORE_PASSWORD e ANDROID_KEY_PASSWORD contêm as senhas correspondentes.

Sem a chave, o fluxo guarda apenas o artefato sem assinatura por dois dias e não cria uma Release. Com a chave configurada, os outros três segredos são obrigatórios. Quando a chave e o arquivo usam a mesma senha, cadastre o mesmo valor nos dois campos de senha.

A execução usa o apksigner, verifica a assinatura e publica Tsumugi.apk e Tsumugi.apk.sha256 em uma release com tag android-N. O aplicativo consulta a release estável mais recente e ignora tags de outro formato. A verificação automática é feita ao abrir o aplicativo, com intervalo de seis horas após uma resposta válida. Em Configurações é possível desativá-la ou consultar imediatamente. O download usa o navegador e a instalação depende do usuário.

## Dados

Não publique keystores, arquivos de configuração locais ou backups pessoais. A pasta .local-test fica fora do controle de versão. Confira o conteúdo preparado com `git diff --cached --stat` antes de publicar.
