package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.entity.StatusTemporada;
import br.com.cana.gestorcana_api.entity.Temporada;
import br.com.cana.gestorcana_api.exception.RegraNegocioException;
import br.com.cana.gestorcana_api.repository.PartidaRepository;
import br.com.cana.gestorcana_api.repository.TemporadaRepository;
import org.springframework.stereotype.Service;

/**
 * Regras de temporada dos dados esportivos, num lugar só:
 * - RN02: temporada ENCERRADA é somente leitura (partida, lance, cartão, presença,
 *   súmula, substituição e arbitragem);
 * - RF03/RF04: a temporada padrão é sempre a VIGENTE, nunca o ano do relógio.
 *
 * O financeiro (contribuições, descontos, despesas) NÃO passa por aqui: continua
 * liberado em ano encerrado. A única exceção é o reajuste da mensalidade
 * (exigirAnoNaoEncerrado). Depende só de repositories, para os services poderem
 * usar sem dependência circular.
 */
@Service
public class RegraTemporada {

    private final TemporadaRepository temporadaRepository;
    private final PartidaRepository partidaRepository;

    public RegraTemporada(TemporadaRepository temporadaRepository, PartidaRepository partidaRepository) {
        this.temporadaRepository = temporadaRepository;
        this.partidaRepository = partidaRepository;
    }

    /** Lança RegraNegocioException (409) se a temporada não for a vigente. */
    public void exigirAberta(Integer temporadaId) {
        Temporada temporada = (temporadaId == null ? null : temporadaRepository.findById(temporadaId).orElse(null));
        if (temporada == null) {
            throw new RegraNegocioException("Temporada não encontrada.");
        }
        if (temporada.getStatus() != StatusTemporada.VIGENTE) {
            throw new RegraNegocioException(
                    "A temporada " + temporada.getAno() + " está encerrada e é somente leitura.");
        }
    }

    /**
     * Reajuste da mensalidade: bloqueia (409, mesma mensagem da RN02) só se a temporada do ano
     * existir e estiver ENCERRADA. Ano sem temporada cadastrada passa: o reajuste só grava a vigência.
     */
    public void exigirAnoNaoEncerrado(int ano) {
        temporadaRepository.findByAno(ano).ifPresent(t -> {
            if (t.getStatus() == StatusTemporada.ENCERRADA) {
                throw new RegraNegocioException("A temporada " + t.getAno() + " está encerrada e é somente leitura.");
            }
        });
    }

    /**
     * Lance, cartão e presença herdam a temporada da partida gravada. Partida
     * inexistente não é assunto desta regra: quem chama trata como já tratava.
     */
    public void exigirPartidaAberta(Integer partidaId) {
        if (partidaId != null) {
            partidaRepository.findById(partidaId).ifPresent(p -> exigirAberta(p.getTemporadaId()));
        }
    }

    /** A temporada vigente; sem ela, RegraNegocioException (409). */
    public Temporada vigente() {
        return temporadaRepository.findByStatus(StatusTemporada.VIGENTE)
                .orElseThrow(() -> new RegraNegocioException("Não existe temporada vigente."));
    }

    /** Filtro das consultas: a temporada pedida ou, sem ela, a vigente. */
    public int idOuVigente(Integer temporadaId) {
        return temporadaId != null ? temporadaId : vigente().getId();
    }
}
