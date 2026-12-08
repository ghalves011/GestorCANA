package br.com.cana.util;

import java.awt.Desktop;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class WhatsAppUtil {

    /**
     * Abre o WhatsApp Web apenas com o texto preenchido.
     * Ideal para enviar em grupos ou quando não se tem o telefone do jogador na tela.
     */
    public static void enviarMensagem(String texto) {
        enviarMensagem(null, texto);
    }

    /**
     * Codifica o texto para a URL do WhatsApp Web, mantendo emojis (UTF-8), quebras de linha (%0A)
     * e o *negrito*. O URLEncoder é feito para formulários e troca o espaço por "+", que o
     * WhatsApp Web pode mostrar como "+" literal; por isso o "+" vira "%20". Um "+" que já
     * estava no texto sai como "%2B" e não é afetado. O "\r\n" (Windows) vira só "\n".
     */
    static String codificar(String texto) {
        String t = texto == null ? "" : texto.replace("\r\n", "\n");
        return URLEncoder.encode(t, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * Link do WhatsApp Web: com telefone, direto na conversa do jogador; sem telefone, o
     * usuário escolhe quem vai receber (recibo, prestação de contas).
     */
    static String montarUrl(String telefone, String texto) {
        String textoCodificado = codificar(texto);
        if (telefone != null && !telefone.trim().isEmpty()) {
            return "https://web.whatsapp.com/send?phone=" + numeroComPais(telefone) + "&text=" + textoCodificado;
        }
        return "https://web.whatsapp.com/send?text=" + textoCodificado;
    }

    /**
     * Só os dígitos do telefone, com o código do país (55), igual ao mobile:
     * - DDD + número (10 ou 11 dígitos) sempre recebe o 55, inclusive o DDD 55 (RS);
     * - 12 ou 13 dígitos começando com 55: o código do país já está lá, mantém.
     * Os demais casos seguem a regra antiga: com 10 dígitos ou mais e sem o 55 na frente, recebe o 55.
     */
    static String numeroComPais(String telefone) {
        String apenasNumeros = telefone.replaceAll("\\D", "");
        int tamanho = apenasNumeros.length();
        if (tamanho >= 10 && (tamanho <= 11 || !apenasNumeros.startsWith("55"))) {
            return "55" + apenasNumeros;
        }
        return apenasNumeros;
    }

    /**
     * Abre o WhatsApp Web direto na conversa do jogador com o texto preenchido.
     */
    public static void enviarMensagem(String telefone, String texto) {
        try {
            String url = montarUrl(telefone, texto);

            // Executa o drible para abrir o navegador padrão do sistema operacional
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(new URI(url));
            } else {
                System.out.println("Erro: O sistema operacional não suporta a ação de abrir o navegador.");
            }

        } catch (Exception e) {
            System.out.println("Erro ao gerar link do WhatsApp: " + e.getMessage());
        }
    }
}
