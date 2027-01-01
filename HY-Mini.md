# HY Mini 1.0

Controle local para Android 8 ou superior, com interface para toque e controle físico. Instale o mesmo APK nos dois aparelhos. Use uma rede privada de confiança e mantenha os dois no mesmo Wi-Fi, sem isolamento de clientes.

1. No HY300 selecione **No projetor**. Se o Android pedir, permita as notificações para poder acompanhar o servidor.
2. No telefone selecione **No celular**. Confira se o identificador de dez caracteres coincide nas duas telas. Só então digite os seis números e toque em **Conectar**. O código dura três minutos ou cinco tentativas. Um novo pareamento substitui o celular anterior.
3. Se a busca falhar, no projetor abra **Ajustes** e **Memória e endereço IP**. Digite o IPv4 no celular e toque em **Buscar**. A rede deve permitir TCP e UDP na porta 39184.
4. Para testar, inicie um vídeo e toque em Vol − e Play / Pausa. O player ativo decide se aceita comandos de mídia. Alguns projetores usam volume fixo. O botão de memória lê a RAM disponível do projetor.
5. Use o controle físico para abrir **Ajustes** no próprio projetor. Os atalhos dependem do firmware. Eles não liberam menus bloqueados. Home, Voltar e setas globais ficam no controle físico.
6. O modo projetor solicita inicialização após reiniciar. Se o fabricante bloquear, abra o aplicativo manualmente. **Desvincular** remove o celular autorizado. **Desligar servidor** também desativa a inicialização automática e mantém o vínculo salvo.

O aplicativo usa TLS com certificado local e vínculo salvo nos dados privados do Android. A descoberta UDP anuncia a impressão digital pública. Não encaminhe a porta pela internet. Sem root, ADB ou serviço de acessibilidade.

## Compilar

Use Linux, JDK 21, zip, SDK Android 36 e build-tools 36.1.0. Defina ANDROID_HOME, KEYSTORE (caminho do arquivo PKCS12 com uma chave) e PASS (senha do arquivo e da chave) no ambiente privado, depois execute `bash build.sh`. Para atualizar uma instalação mantenha a chave original e incremente versionCode. Nunca publique a chave ou a senha.

O fluxo do GitHub Actions gera um APK de teste com chave descartável. Ele não atualiza a versão assinada com a chave privada.
