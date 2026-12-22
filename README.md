# Cantuccini Sidebar

Sidebar flutuante minimalista para Android (One UI / Android 12+), com blur nativo ao vivo, transparência, ruído monocromático fino e borda de vidro, feita em **Kotlin puro + Android Views nativas** (zero bibliotecas externas de runtime e **sem permissão de internet**).

Projetada para ser acionada pelo **Samsung One Hand Operation+** (ou qualquer atalho de app), sem alça fixa na tela.

## Edições (Flavors)

Cada release publica dois APKs assinados com a mesma chave:

| Edição | APK | Instalação | Recursos extras |
|---|---|---|---|
| **`safe`** *(recomendado para Obtainium)* | `Cantuccini-Sidebar-safe-vX.Y.Z.apk` | Livre via **Obtainium** ou navegador (sem bloqueio de Proteção contra Fraudes do Play Protect) | Sem `AccessibilityService`. Inclui os 6 botões padrão (overlay do Assistente/Gemini via `Activity.showAssist()`, AI Select, App em modo janela, App normal, Activity exportada, Atalho/URI). |
| **`full`** *(com Acessibilidade)* | `Cantuccini-Sidebar-full-vX.Y.Z.apk` | Via **`adb install`** (a Proteção contra Fraudes do Play Protect bloqueia sideload via navegador de APKs com `BIND_ACCESSIBILITY_SERVICE`) | Tudo do `safe` + `CantucciniAccessibilityService` para **Painel Rápido** e **Painel de Notificações**. |

### Instalação via Obtainium (`safe`)

1. No **Obtainium**, adicione o repositório `https://github.com/alghostzx/Cantuccini-Sidebar`.
2. Em **Filter APKs by Regular Expression**, use:
   ```regex
   Cantuccini-Sidebar-safe-.*\.apk
   ```
3. Instale e conceda a permissão **"Exibir sobre outros apps"** quando solicitado ao abrir as Configurações.

### Instalação via `adb` (`full`)

```bash
adb install Cantuccini-Sidebar-full-v0.2.1.apk
# No Android 15+/One UI, libere configurações restritas para ativar a Acessibilidade:
adb shell appops set com.cantuccini.sidebar ACCESS_RESTRICTED_SETTINGS allow
```

*(Alternativamente, libere pelo celular em `Configurações → Aplicativos → Cantuccini Sidebar → ⋮ → Permitir configurações restritas`.)*

Depois, abra as Configurações do Cantuccini e ative **Sobreposição** e **Acessibilidade (`Cantuccini Sidebar (Full)`)**.

## Recursos

- **Visual translúcido**: pílula flutuante com blur nativo ao vivo (`SemBlurInfo` na One UI / `FLAG_BLUR_BEHIND` em outros aparelhos), textura de *noise* acima do blur, borda de vidro de 1dp no `foreground`, cor/opacidade personalizáveis, lado da tela, posição vertical, altura máxima, tamanho dos ícones e duração da animação em `ms`.
- **Botões configuráveis**:
  1. Assistente (Gemini) `[único]`
  2. AI Select da One UI `[único]`
  3. Abrir app em modo janela (pop-up da One UI) `[múltiplos]`
  4. Abrir app normalmente `[múltiplos]`
  5. Abrir Activity exportada de um app (com busca e botão de teste) `[múltiplos]`
  6. Abrir Atalho existente (`ACTION_CREATE_SHORTCUT` ou URI/Intent manual) `[múltiplos]`
  7. Abrir Painel Rápido `[único — apenas flavor full]`
  8. Abrir Painel de Notificações `[único — apenas flavor full]`
- **Sem `INTERNET`**: apenas `SYSTEM_ALERT_WINDOW`, `QUERY_ALL_PACKAGES` (e `BIND_ACCESSIBILITY_SERVICE` exclusivamente no flavor `full`).
- **Backup local**: exportar e importar configuração em JSON pelo seletor de arquivos do sistema (compatível entre `safe` e `full`).

## Build (100% isolado via Docker)

Nenhum pacote Android/JDK/Gradle é necessário no host.

```bash
./build.sh release   # testes unitários + APKs safe e full assinados + verificação de permissões e 16KB
./build.sh debug     # APKs debug (safe e full)
./build.sh test      # apenas testes unitários (safe e full)
./build.sh verify    # verifica ausência de INTERNET, ausência de Acessibilidade no safe, 16KB e assinatura
```

### Assinatura local

Armazene `cantuccini-release.jks` e `keystore.properties` fora do repositório e aponte o symlink `keystore` para esse diretório (ignorado pelo `.gitignore`). O `build.sh` resolve o destino real e o monta como somente leitura (`:ro`) no container.
