# HY Mini 1.3

Atualize o aplicativo no projetor e no celular. Se o Android oferecer a opção Atualizar, aceite. Não é preciso apagar os dados das versões anteriores assinadas com a mesma chave. A identidade local mudou. Pareie novamente uma vez usando o novo código.

## Primeira conexão

1. Coloque os dois aparelhos na mesma rede Wi-Fi de confiança. No HY300, escolha **No projetor**. Se o código expirar, abra **Opções** e escolha **Novo código**.
2. No celular, escolha **No celular**. Confira se o ID coincide com o da projeção. Digite os seis números, incluindo eventuais zeros à esquerda, e toque em **Conectar**. O código vale três minutos e aceita até cinco tentativas. Um novo pareamento substitui o celular anterior.
3. Se a busca falhar, abra **Opções** no projetor e selecione **Ver endereço IP**. No celular, abra **Opções**, escolha **Conectar por IP** e informe esse endereço. Toque em **Buscar**, confira o ID e conecte com o código.
4. Inicie um vídeo e teste o volume e a pausa. O player ativo decide se aceita os comandos. Alguns projetores têm volume fixo. Consulte a memória pelo menu do celular.

## Se houver erro

O projetor testa uma conexão TLS consigo mesmo antes de mostrar o código. Isso confirma o funcionamento local, mas não testa a rede nem o celular. A tela do celular informa se a falha ocorreu na rede, na negociação TLS, no envio ou na resposta. No projetor, Opções > Diagnóstico mostra o resultado local e o último erro. A descoberta manual por IP interrompe uma consulta de certificado sem enviar credenciais e pode aparecer no histórico de diagnóstico até a próxima conexão bem-sucedida.

A identidade TLS é gerada no projetor e a chave de software fica no diretório privado sem backup do aplicativo. O ID exibido é um prefixo da impressão digital do certificado. A cada comando, o celular exige a impressão digital completa salva. A chave de assinatura do APK é separada dessa identidade.


A busca automática usa UDP 39184. A conexão manual usa diretamente TCP 39184 com TLS. O roteador precisa permitir a comunicação entre os aparelhos. Redes para visitantes podem isolar clientes mesmo quando os dois aparecem no mesmo Wi-Fi. Não abra portas para a internet. Se o ID for diferente, não envie o código.

Se o projetor mostrar “Celular salvo” mas o telefone continuar pedindo código, gere outro em Opções e repita o pareamento. Se precisar revogar um celular, escolha Desvincular celular no projetor. Desligar servidor desativa também a inicialização automática, preservando o vínculo. O fabricante pode exigir que você abra o aplicativo manualmente depois de reiniciar.

Use o controle físico para abrir **Opções** e **Ajustes do Android** no projetor. Os atalhos dependem do firmware. O aplicativo não libera menus bloqueados. Home, Voltar e setas globais ficam no controle físico. Sem root, ADB ou serviço de acessibilidade.

## Compilar

Use Linux, JDK 21, zip, SDK Android 36 e build-tools 36.1.0. Defina ANDROID_HOME, KEYSTORE (caminho do arquivo PKCS12 com uma chave) e PASS (senha do arquivo e da chave) no ambiente privado, depois execute `bash build.sh`. Para atualizar uma instalação, mantenha a chave original e incremente versionCode. Nunca publique a chave ou a senha.

O fluxo do GitHub Actions gera um APK de teste com chave descartável. Ele não atualiza a versão assinada com a chave privada.

## Atualização 1.3

Atualize os dois aparelhos. Na primeira vez após a atualização, o vínculo antigo é apagado porque o ID passa a identificar a chave pública. A busca usa mDNS via Android NSD e broadcast UDP. O aplicativo verifica a identidade em uma conexão TLS antes de pedir confirmação. Confira o ID na projeção e no celular. Se forem iguais, confirme o envio do código. A opção de IP manual continua disponível. Trocas futuras de endereço não exigem um novo pareamento se a chave permanecer igual e a rede permitir descoberta.
