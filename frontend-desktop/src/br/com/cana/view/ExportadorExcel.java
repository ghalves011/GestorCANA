package br.com.cana.view;

import br.com.cana.service.ApiClient;
import br.com.cana.service.DespesaService;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * "Exportar Excel" das telas financeiras (despesas, inadimplentes e caixa).
 *
 * 1. Baixa o .xlsx da API (com a chave; a planilha é montada lá, com o Apache POI).
 * 2. Abre o "Salvar como…" já com o nome sugerido pela API (ex.: Caixa_2026.xlsx).
 * 3. Grava e oferece "Abrir arquivo" (abre no Excel, ou no programa padrão de .xlsx).
 */
final class ExportadorExcel {

    private static final String TITULO = "Exportar Excel";

    // Lembra a última pasta escolhida enquanto o programa estiver aberto
    private static File ultimaPasta;

    private ExportadorExcel() {
    }

    static void exportar(Component pai, String endpoint, String nomePadrao) {
        ApiClient.Arquivo arquivo;
        try {
            pai.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            arquivo = ApiClient.baixarOuFalha(endpoint);
        } catch (Exception ex) {
            EstiloDespesa.mensagem(pai, "Não foi possível gerar a planilha: " + DespesaService.mensagemDeErro(ex),
                    TITULO, JOptionPane.ERROR_MESSAGE);
            return;
        } finally {
            pai.setCursor(Cursor.getDefaultCursor());
        }

        File destino = escolherDestino(pai, arquivo.nome() != null ? arquivo.nome() : nomePadrao);
        if (destino == null) {
            return; // cancelou
        }

        try {
            Files.write(destino.toPath(), arquivo.conteudo());
        } catch (IOException ex) {
            EstiloDespesa.mensagem(pai, "Não foi possível salvar o arquivo:\n" + destino.getAbsolutePath()
                    + "\n\nSe ele estiver aberto no Excel, feche e tente de novo.", TITULO, JOptionPane.ERROR_MESSAGE);
            return;
        }
        ultimaPasta = destino.getParentFile();

        int escolha = EstiloDespesa.escolher(pai, "Planilha salva em:\n" + destino.getAbsolutePath(), TITULO,
                JOptionPane.INFORMATION_MESSAGE, "Abrir arquivo", "Fechar");
        if (escolha == 0) {
            abrir(pai, destino);
        }
    }

    /** "Salvar como…" com o nome sugerido. Devolve null se a pessoa cancelar. */
    private static File escolherDestino(Component pai, String nomeSugerido) {
        File pasta = ultimaPasta != null ? ultimaPasta : new JFileChooser().getFileSystemView().getDefaultDirectory();
        JFileChooser seletor = new JFileChooser(pasta);
        seletor.setDialogTitle("Salvar planilha");
        seletor.setAcceptAllFileFilterUsed(false);
        seletor.setFileFilter(new FileNameExtensionFilter("Planilha do Excel (*.xlsx)", "xlsx"));
        seletor.setSelectedFile(new File(pasta, nomeSugerido));
        EstiloDespesa.aplicar(seletor);

        while (true) {
            if (seletor.showSaveDialog(pai) != JFileChooser.APPROVE_OPTION) {
                return null;
            }
            File escolhido = seletor.getSelectedFile();
            if (!escolhido.getName().toLowerCase().endsWith(".xlsx")) {
                escolhido = new File(escolhido.getParentFile(), escolhido.getName() + ".xlsx");
            }
            if (!escolhido.exists()) {
                return escolhido;
            }
            int resposta = EstiloDespesa.confirmar(pai, "O arquivo " + escolhido.getName()
                    + " já existe.\nDeseja substituir?", TITULO, JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (resposta == JOptionPane.YES_OPTION) {
                return escolhido;
            }
        }
    }

    private static void abrir(Component pai, File arquivo) {
        try {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                throw new UnsupportedOperationException();
            }
            Desktop.getDesktop().open(arquivo);
        } catch (Exception ex) {
            EstiloDespesa.mensagem(pai, "Não foi possível abrir o arquivo automaticamente.\n"
                    + "Abra pela pasta: " + arquivo.getParentFile().getAbsolutePath(), TITULO,
                    JOptionPane.WARNING_MESSAGE);
        }
    }
}
