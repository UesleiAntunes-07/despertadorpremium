# Despertador Ueslei

Despertador Android que toca com a tela bloqueada, fala uma saudação em voz alta
depois de alguns segundos e emenda numa playlist de músicas em ordem aleatória.

## O que ele faz

- Agenda o alarme com `setAlarmClock`, a API de despertador do Android: funciona com
  a tela bloqueada e não é adiada pelo Doze (modo de economia).
- Toca o toque padrão de alarme no volume de alarme (sobe para 85% se estiver baixo).
- Depois de X segundos (padrão 12), o toque para e a voz fala:
  *"Olá Ueslei, bom dia. Agora são 6 horas e 30. Hora de levantar."*
- Em seguida começa a playlist, embaralhada a cada disparo e re-embaralhada a cada volta,
  então a ordem nunca repete.
- Para desligar, precisa acertar uma conta de matemática (pode desativar nos ajustes).
  O botão voltar não fecha o alarme.
- Reagenda sozinho para o dia seguinte e depois de reiniciar o telefone.

## Como gerar o APK sem Android Studio

1. Crie um repositório novo no GitHub (pode ser privado).
2. Suba todos os arquivos desta pasta para a branch `main`.
3. O GitHub Actions compila sozinho. Acompanhe na aba **Actions**.
4. Quando terminar, abra a execução e baixe o artefato **despertador-apk**.
5. Descompacte o `.zip`, mande o `app-debug.apk` para o telefone e instale
   (vai pedir para liberar "instalar apps desconhecidos").

Se preferir pela linha de comando, com o GitHub CLI:

```bash
cd despertador
git init && git add . && git commit -m "despertador"
gh repo create despertador --private --source=. --push
```

## Primeira vez no telefone

Abra o app e toque nos três botões de permissão, em ordem:

1. **Permitir alarmes exatos** — sem isso o Android atrasa o alarme.
2. **Liberar da economia de bateria** — sem isso o sistema pode matar o app de madrugada.
3. **Abrir ajustes do app** — procure por *Mostrar na tela de bloqueio* e
   *Notificações em tela cheia* e deixe ligados.

Em Xiaomi, Samsung e Motorola procure também por **Iniciar automaticamente**
(ou *Autostart*) e deixe ligado.

Depois escolha as músicas, defina o horário e toque em **Salvar e agendar**.
Use **Testar agora** para disparar em 10 segundos: bloqueie a tela logo depois
para ver o comportamento real.

## Sobre as músicas e o Spotify

A playlist usa arquivos de áudio do próprio telefone, escolhidos pelo seletor
de arquivos do Android (dá para marcar vários de uma vez). A permissão fica
salva, então vale também para músicas baixadas em pastas como Download e Music.

O Spotify ficou de fora de propósito: o SDK dele exige conta Premium, cadastro
de um app no painel de desenvolvedor e um login dentro do app — e, mesmo assim,
mandar o Spotify tocar com a tela bloqueada costuma exigir desbloquear o
telefone, o que derruba justamente a parte que importa aqui. Músicas locais
tocam direto, sem depender de rede nem de outro app.

## Estrutura

| Arquivo | Papel |
|---|---|
| `MainActivity.kt` | tela de ajustes: horário, nome, playlist, permissões |
| `AlarmScheduler.kt` | agenda e cancela o alarme no sistema |
| `AlarmReceiver.kt` | recebe o disparo e sobe o serviço |
| `AlarmService.kt` | toque, voz (TTS) e playlist aleatória |
| `AlarmActivity.kt` | tela que aparece sobre o bloqueio, com a conta para desligar |
| `BootReceiver.kt` | reagenda depois de reiniciar o telefone |
