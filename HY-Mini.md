# HY Mini 2.1

Atualize o mesmo APK nos dois aparelhos. A versão 2.0 mantém a conexão da 1.3. Se for a primeira instalação, escolha No projetor e No celular na mesma rede, compare os identificadores e digite o código de seis dígitos. A busca usa NSD e UDP, com alternativa por IP nas opções.

## Ativação no projetor

Selecione Ativar controle, confirme e habilite HY Mini Controle nas configurações de acessibilidade. Essa permissão permite examinar a janela ativa e executar comandos do celular pareado. Ative apenas no projetor e em uma rede de confiança. Revogue no mesmo menu. Em Opções do projetor você pode desvincular o celular ou desligar o servidor. Não exponha as portas do aplicativo à internet.

## Uso

O ícone de três linhas abre opções do aplicativo. Os três pontos tentam abrir o menu do Android e mostram a lista de apps quando o sistema recusa. Energia abre o diálogo de energia, se o sistema permitir. O direcional utiliza ações do Android e tenta mover o foco nas telas acessíveis. Algumas interfaces não oferecem controles acessíveis. A mídia depende de um player ativo que aceite comandos. Os atalhos precisam do aplicativo instalado.

Para escrever, selecione um campo no projetor, toque no teclado do celular, digite e envie. Isso substitui o conteúdo inteiro do campo compatível. Campos marcados como senha são recusados. Não envie dados sensíveis. 

## Projeto

Java e Android SDK 36. Defina ANDROID_HOME, KEYSTORE e PASS em ambiente privado e execute bash build.sh com JDK 21 e build-tools 36.1.0. O teste na nuvem usa chave descartável e fundo liso. O arquivo privado res/drawable-nodpi/rabbit.webp só é carregado na tela do controle.

## Navegação na versão 2.1

No projetor, abra Ativar controle e confirme para ver os caminhos disponíveis. Tente Abrir acessibilidade, depois Abrir serviço HY Mini ou as alternativas encontradas. Se o menu funcionar, ative HY Mini Controle apenas no projetor. O diagnóstico informa se o serviço está ativo e os indicadores de depuração que o Android deixa consultar. Não testa portas nem concede permissões.

Se a acessibilidade estiver ausente, use o celular como teclado físico. Isso requer Android 9 ou superior com perfil Bluetooth HID Device e um projetor que aceite teclado Bluetooth.

1. Ligue o Bluetooth dos dois aparelhos. Mantenha o Wi-Fi e o pareamento do HY Mini.
2. No celular conectado, abra o menu superior e Teclado Bluetooth. Autorize Dispositivos próximos. Se ainda não estiverem pareados, selecione Tornar celular visível.
3. No projetor use Ativar controle > Confirmar > Bluetooth do projetor ou o menu original de Bluetooth. Procure o nome do celular e confirme o pareamento nos dois.
4. No celular volte ao menu Teclado Bluetooth e escolha Conectar no nome do projetor. Mantenha o controle aberto. Se o Android encerrar a sessão, selecione o dispositivo novamente.

Setas, OK, Início, Voltar, Menu e mídia passam pelo Bluetooth quando conectado. Se Voltar não responder, tente Voltar via Esc. O mapeamento depende do receptor. O campo de envio de texto, Recentes e o menu de energia ainda precisam de acessibilidade. Sem essa permissão, a lista de aplicativos funciona via Wi-Fi e abrir um app exige que o HY Mini esteja em primeiro plano no projetor.
