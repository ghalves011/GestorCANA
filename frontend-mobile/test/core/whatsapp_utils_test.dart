import 'package:flutter_test/flutter_test.dart';
import 'package:gestorcana_mobile/core/utils/whatsapp_utils.dart';

void main() {
  test('Telefone formatado vira wa.me com o 55 na frente', () {
    expect(WhatsAppUtils.buildUri('Oi', telefone: '(19) 99999-8888').toString(), 'https://wa.me/5519999998888?text=Oi');
  });

  test('Sem texto (inadimplente): só abre a conversa, sem ?text=', () {
    expect(WhatsAppUtils.buildUri('', telefone: '(19) 99999-8888').toString(), 'https://wa.me/5519999998888');
  });

  test('DDD 55 (RS) também recebe o código do país', () {
    expect(WhatsAppUtils.buildUri('', telefone: '(55) 99999-8888').toString(), 'https://wa.me/5555999998888');
    expect(WhatsAppUtils.buildUri('', telefone: '(55) 3222-1111').toString(), 'https://wa.me/555532221111');
  });

  test('Já com o 55: não repete', () {
    expect(WhatsAppUtils.buildUri('', telefone: '+55 (19) 99999-8888').toString(), 'https://wa.me/5519999998888');
  });

  test('Sem telefone: o WhatsApp escolhe o contato', () {
    expect(WhatsAppUtils.buildUri('Oi tudo bem').toString(), 'https://wa.me/?text=Oi%20tudo%20bem');
  });
}
