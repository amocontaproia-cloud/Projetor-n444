# HY Mini 2.8

Atualize por cima da versão anterior nos dois aparelhos. Comece pelo projetor. Não apague os dados. No Android TV, o receptor aparece diretamente. Se o HY300 abrir na tela de pareamento do celular, escolha Opções → No projetor. Se já estiver como controle, escolha Opções → Trocar modo. No celular, o controle abre direto quando existe um vínculo salvo. No primeiro uso, compare o ID curto antes de confirmar o código. Em redes que bloqueiam anúncios, use Opções → Conectar por IP. O endereço direto também precisa estar liberado pelo roteador.

## Teclado pelo celular

1. Uma vez no projetor, entre em Teclado → 1. Ativar. Habilite HY Mini Teclado no Android apenas se confiar no aplicativo. Deixe o teclado habitual selecionado para que o HY Mini possa lembrar qual restaurar.
2. No telefone, abra Opções → Internet ADB. Teste a conexão e autorize no projetor se solicitado. Use apenas em uma rede privada de confiança. A depuração clássica pode dar controle amplo do aparelho. Desative-a quando não precisar.
3. Escolha Opções → Teclado do projetor → Usar HY Mini agora. Para repetir a seleção ao entrar no controle, use a opção Usar HY Mini ao abrir o controle. Essa preferência é opcional e começa desligada. A troca atua somente em teclados já habilitados. Exige ADB clássico autorizado e compatibilidade do firmware.
4. Para desfazer, escolha Voltar ao teclado anterior. Isso também desativa a troca automática. Se não houver um anterior registrado, use Trocar teclado na projeção. Para deixar de receber eventos, abra Sincronização de texto e desative.

Mantenha o controle aberto para receber avisos de pesquisa. O teclado embutido de um aplicativo pode não usar o teclado do Android. Evite digitar informações privadas. O filtro depende da marcação do campo pelo aplicativo. O rascunho do celular fica em RAM, válido para a mesma sessão por até cinco minutos. O celular não lê o texto que já estava no campo do projetor.

## Diagnóstico

Use Opções → Diagnóstico no aparelho afetado. Copie ou exporte o TXT pelo seletor de arquivos do Android. Limpar histórico remove os registros do app e oculta eventos do sistema anteriores à limpeza. O Android pode não fornecer um motivo. A última falha Java pode corresponder a uma execução anterior. Consumo de CPU é tempo acumulado do processo. O relatório mostra PSS, uma estimativa da parcela de RAM ocupada pelo processo. Sem envio automático.

## Conexão persistente e estabilidade (2.7)

O ADB agora pertence a um serviço em primeiro plano do celular, com notificação de controle ativo. Minimizar, voltar ou recriar a tela não encerra o socket. O serviço tenta primeiro a porta confirmada, testa a sessão após 12 segundos de inatividade e tenta recuperar a conexão automaticamente com pausas crescentes. A descoberta continua restrita ao HY Mini pareado. Não há bloqueio permanente de suspensão (wake lock). O Android, o Wi-Fi e o firmware do projetor podem interromper o serviço ou a conexão; forçar parada sempre encerra o aplicativo. Ao abrir novamente, o vínculo e a autorização são reutilizados quando válidos. Para parar voluntariamente, use Desconectar na notificação ou Opções → Internet ADB → Desativar.

A falha Java de encerramento TLS durante a pausa da tela foi reproduzida no teste da 2.6. Agora o fechamento TLS roda fora da thread da interface, inclusive durante timeout e encerramento do servidor. Opções → Diagnóstico mostra o último registro Java local, com tipos e linhas da pilha, sem texto de pesquisa, PIN ou token. O registro não oculta a falha nem reinicia o app à força.

## Pesquisa automática

1. Atualize os dois aparelhos. Apenas no projetor, abra Teclado → 1. Ativar e habilite HY Mini Teclado no Android. Volte ao aplicativo e abra Teclado → 2. Escolher para selecioná-lo. Se a lista do fabricante for diferente, procure Idioma e entrada ou Teclado virtual. Um teclado pode interagir com o que você digita. Ative apenas se confiar no aplicativo.
2. Deixe o controle aberto no celular e entre numa pesquisa no projetor com qualquer controle. Quando aparecer “Digite no celular”, use o teclado do telefone. Toque em Pesquisar para concluir. Fechar encerra a edição sem desfazer o texto já enviado.
3. Para voltar ao teclado anterior, use Trocar teclado na projeção ou Teclado → 2. Escolher. Opções → Teclado do projetor → Sincronização de texto no celular pausa os avisos, sem mudar o teclado do Android.

## Digitação rápida na versão 2.6

No celular, a pesquisa aparece numa barra integrada logo acima do teclado do Android. O X fecha a edição e a tecla de pesquisa ou o botão de confirmação envia a ação do campo. O texto é enviado assim que muda, com apenas um estado aguardando confirmação. Se você digitar rapidamente, o próximo envio contém a edição mais recente. A conexão TLS permanece aberta durante o uso em primeiro plano e transporta tanto os eventos do projetor como os textos, sem abrir uma conexão por tecla. Ao perder a conexão, o celular mantém o texto em memória e tenta reconectar. Só reenvia a edição para o mesmo identificador de campo; uma pesquisa de entrega incerta deve ser confirmada pelo usuário. A sincronização para ao sair do aplicativo.

O teclado do projetor avisa o celular pareado quando o Android abre ou fecha um campo de texto compatível. A sessão usa TLS local, independente do ADB e da acessibilidade. Só o trecho digitado no celular é sincronizado. Texto preexistente não é lido ou espelhado. Use um campo vazio para começar. O painel não recebe campos identificados como senha, campos numéricos ou privados. Não digite segredos. Alguns apps usam teclados próprios ou ignoram a composição de texto do Android. Nesses casos o modo automático pode não funcionar. O botão manual de teclado continua disponível com acessibilidade.

## Estabilidade do controle

Com o vínculo da 2.3 salvo, aguarde ADB ativo. A porta é descoberta novamente, sem fixar 3268. Após quatro segundos de pausa, o próximo toque verifica a sessão. Na versão 2.7, há uma verificação leve a cada 12 segundos de inatividade enquanto o serviço estiver executando. Se a conexão falhar, o celular tenta recuperar a porta confirmada e, se necessário, busca novamente o serviço. Use Buscar novamente se o IP do projetor mudar e a rede do celular continuar igual.

A fila comporta 12 toques, um por vez. Um toque pendente por mais de seis segundos expira. Se o teste anterior ao envio falhar ou o canal for explicitamente recusado antes de abrir, o controle pode tentar o toque mais uma vez. Energia nunca é repetido. Em caso de entrega incerta, o celular avisa, descarta os toques pendentes e não repete o comando. Confira a projeção antes de tocar de novo.

Opções → Internet ADB mostra até cinco eventos da sessão e o tempo entre toque e resposta. OK significa que o Android aceitou o comando. O aplicativo em primeiro plano pode ignorar a tecla. O histórico fica em memória e é apagado ao redefinir o vínculo ou encerrar a tela do controle.

## HY300 com Internet ADB

1. Atualize o APK no celular e no projetor sem desinstalar. Deixe o HY Mini em modo projetor. Mantenha ambos no mesmo Wi-Fi privado.
2. Ative Internet ADB no projetor. No celular, aguarde o estado Conectado e abra Opções → Internet ADB → Testar e ativar. Aguarde a busca. Use Manual somente se souber a porta correta.
3. Se o Android pedir autorização no projetor, confirme apenas a solicitação que você iniciou. O celular aguarda até 45 segundos. Alguns aparelhos não mostram aviso.
4. Quando aparecer ADB ativo, abra uma lista no projetor, mova o foco com as setas, pressione OK, Voltar e Início. O teste inicial valida a conexão e a execução de um comando simples. Cada app decide como reage às teclas.
5. A porta fica salva após o teste bem-sucedido. Se a conexão cair, use Opções → Internet ADB para testar novamente. Em caso de recusa, confira a porta e a opção Internet ADB. Se não houver resposta, verifique o Wi-Fi e o isolamento de clientes no roteador. O pareamento moderno por TLS com código separado não é compatível com esta opção.

O modo ADB envia setas, OK, Início, Voltar, Menu, Recentes, Notificações, Esc, mídia e Energia. Energia pode colocar o projetor em espera e interromper a rede. O volume e o mudo mantêm o caminho anterior. Texto ainda exige acessibilidade e os atalhos de apps podem exigir o receptor em primeiro plano. A opção de Bluetooth continua disponível com ADB desativado.

ADB clássico transmite sem criptografia e permite ações de depuração. Nunca exponha a porta à internet. Para encerrar, escolha Desativar no celular e desligue Internet ADB no projetor. A primeira ação não revoga a autorização no Android. Para revogá-la, consulte as opções de desenvolvedor do projetor.

## Descoberta automática

O celular identifica o receptor pelo vínculo salvo, consulta a configuração que o Android permite ler e escuta os anúncios de serviço do ADB. A busca aceita apenas o endereço do projetor pareado. Na troca de Wi-Fi ou de Ethernet, o celular verifica o receptor atual. Só refaz a busca se o vínculo não responder, evitando derrubar uma sessão saudável.

A preferência é a porta clássica anunciada, seguida da configuração do projetor e da última porta confirmada. Sem essas informações, o aplicativo tenta 5555 se não houver anúncio de ADB moderno. Uma porta anunciada como TLS ou pareamento nunca é selecionada automaticamente para ADB clássico. A configuração do Android pode estar oculta ou desatualizada. Somente “ADB ativo” confirma que o teste foi aceito.

Em caso de falha, toque em Copiar no diálogo de diagnóstico. Ele inclui IP local, porta ou tipo de serviço, modelo e indicadores de acessibilidade e depuração disponíveis. Não contém PIN nem chave de conexão. A busca não modifica a rede nem liga serviços no projetor.

## Alternativa via acessibilidade no projetor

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
