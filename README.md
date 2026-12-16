# Meu Financeiro

Aplicativo Android pessoal para controle de receitas, despesas, calendário financeiro, contas futuras e cartões de crédito.

## Tecnologias
- Kotlin + Jetpack Compose
- Armazenamento local (primeira etapa)
- Notificações Android (etapa seguinte)
- GitHub Actions para gerar APK

## Build
O workflow **Android APK** em Actions compila o projeto e publica o APK como artefato.

## Roadmap
1. Estrutura inicial e painel.
2. Lançamentos persistidos localmente e calendário por dia.
3. Contas futuras com alertas individuais.
4. Cartões, fechamento de fatura e parcelamentos.
5. Backup manual e automático, relatórios e temas.


## Assinatura de versões
O workflow usa os Repository Secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` e `SIGNING_KEY_PASSWORD` para gerar APKs Release assinados com a chave permanente.


Build de validação da assinatura permanente: configuração dos Secrets atualizada em 16/12/2026.


Validação da nova chave de assinatura: workflow acionado após atualização dos Repository Secrets.


Validação da assinatura: atualização do Secret Base64 informada pelo mantenedor; executar nova compilação Release.
