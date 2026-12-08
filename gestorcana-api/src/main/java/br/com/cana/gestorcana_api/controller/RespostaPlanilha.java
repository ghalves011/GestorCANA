package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.service.ExportacaoExcelService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Resposta com um .xlsx para baixar: Content-Type do Excel e o nome do arquivo no Content-Disposition. */
final class RespostaPlanilha {

    private RespostaPlanilha() {
    }

    static ResponseEntity<byte[]> de(byte[] conteudo, String nomeArquivo) {
        ContentDisposition disposicao = ContentDisposition.attachment()
                .filename(nomeArquivo) // nomes sempre em ASCII: Caixa_2026.xlsx
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(ExportacaoExcelService.CONTENT_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
                .contentLength(conteudo.length)
                .body(conteudo);
    }
}
