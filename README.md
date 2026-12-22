# Cantuccini Sidebar

Sidebar flutuante minimalista para Android (One UI / Android 12+), inspirada no estilo *Blur my Shell* (blur nativo ao vivo, transparência, ruído monocromático fino e borda de vidro), feita em **Kotlin puro + Android Views nativas** (zero bibliotecas externas de runtime e **sem permissão de internet**).

Projetada para ser acionada pelo **Samsung One Hand Operation+** (ou qualquer atalho de app), sem alça fixa na tela.

## Recursos

- **Visual *Blur my Shell***: pílula flutuante com blur ao vivo restrito à barra, textura de *noise* configurável, cor/opacidade personalizáveis, posição vertical, altura máxima, tamanho dos ícones e duração da animação em `ms`.
- **8 tipos de botões**:
  1. Assistente (Gemini sobreposto) `[único]`
  2. AI Select da One UI `[único]`
  3. Abrir app em modo janela (pop-up da One UI) `[múltiplos]`
  4. Abrir app normalmente `[múltiplos]`
  5. Abrir Activity exportada de um app (com busca e botão de teste) `[múltiplos]`
  6. Abrir Atalho existente (`ACTION_CREATE_SHORTCUT` ou URI/Intent manual) `[múltiplos]`
  7. Abrir Painel Rápido `[único]`
  8. Abrir Painel de Notificações `[único]`
- **Sem `INTERNET`**: apenas `SYSTEM_ALERT_WINDOW`, `QUERY_ALL_PACKAGES` e serviço de acessibilidade opcional (para Painel Rápido e Notificações).
- **Backup local**: exportar e importar configuração em JSON pelo seletor de arquivos do sistema.

## Build (100% isolado via Docker)

Nenhum pacote Android/JDK/Gradle é necessário no host.

```bash
./build.sh release   # testes unitários + APK release assinado + checagem de permissões e 16KB
./build.sh debug     # APK debug
./build.sh test      # apenas testes unitários
./build.sh verify    # verifica ausência de INTERNET, alinhamento 16KB e assinatura
```

### Assinatura local

Coloque `cantuccini-release.jks` e `keystore.properties` em um diretório fora do repositório e aponte o symlink `keystore` para ele (ignorado pelo `.gitignore`). O `build.sh` resolve o destino real e o monta como somente leitura (`:ro`) no container.
