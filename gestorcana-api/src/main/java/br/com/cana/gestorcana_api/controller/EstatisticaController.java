package br.com.cana.gestorcana_api.controller;

import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.service.PartidaService;
import br.com.cana.gestorcana_api.service.RegraTemporada;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/estatisticas")
public class EstatisticaController {

    @Autowired
    private PartidaService partidaService;

    @Autowired
    private RegraTemporada regraTemporada;

    /** Gols, cartões e presença da temporada pedida; sem "temporada", da vigente. */
    @GetMapping
    public List<Object[]> obterEstatisticas(@RequestParam(required = false) Integer temporada) {
        return partidaService.carregarDadosTelaEstatisticas(regraTemporada.idOuVigente(temporada));
    }

    // --- Erros (só deste controller) ---

    /** Regra de negócio (ex.: temporada encerrada): 409 com a mensagem em texto simples. */
    @ExceptionHandler(RegraNegocioException.class)
    public ResponseEntity<String> tratarRegraNegocio(RegraNegocioException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .contentType(new MediaType(MediaType.TEXT_PLAIN, java.nio.charset.StandardCharsets.UTF_8))
                .body(e.getMessage());
    }
}