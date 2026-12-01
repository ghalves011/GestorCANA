package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.dto.DespesaDTO;
import br.com.cana.gestorcana_api.dto.DespesaRequestDTO;
import br.com.cana.gestorcana_api.dto.TipoDespesaDTO;
import br.com.cana.gestorcana_api.entity.Despesa;
import br.com.cana.gestorcana_api.entity.TipoDespesa;
import br.com.cana.gestorcana_api.exception.ValidacaoException;
import br.com.cana.gestorcana_api.repository.DespesaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Despesas da associação (RF13-RF16).
 * O Bean Validation do DespesaRequestDTO cobre cada campo sozinho; aqui ficam as regras
 * que dependem de mais de um campo e as que dependem de "hoje".
 */
@Service
public class DespesaService {

    // O container roda em UTC: depois das 21h de Brasília, LocalDate.now() do servidor
    // já é "amanhã" e @PastOrPresent aceitaria uma data futura. Por isso o fuso é fixo (RN07).
    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");

    private final DespesaRepository repository;
    private final Clock relogio;

    @Autowired
    public DespesaService(DespesaRepository repository) {
        this(repository, Clock.system(FUSO_BRASIL));
    }

    // Usado nos testes para fixar o instante de "agora".
    DespesaService(DespesaRepository repository, Clock relogio) {
        this.repository = repository;
        this.relogio = relogio;
    }

    /** Hoje no Brasil, qualquer que seja o fuso do servidor ou do relógio. */
    LocalDate hoje() {
        return LocalDate.ofInstant(relogio.instant(), FUSO_BRASIL);
    }

    /**
     * Despesas do período [inicio, fim], da mais recente para a mais antiga.
     * Sem nenhuma data: o mês atual. Só com o início: até o fim daquele mês.
     * Só com o fim: desde o dia 1º daquele mês.
     */
    public List<DespesaDTO> listar(LocalDate inicio, LocalDate fim) {
        if (inicio == null && fim == null) {
            YearMonth mesAtual = YearMonth.from(hoje());
            inicio = mesAtual.atDay(1);
            fim = mesAtual.atEndOfMonth();
        } else if (fim == null) {
            fim = YearMonth.from(inicio).atEndOfMonth();
        } else if (inicio == null) {
            inicio = YearMonth.from(fim).atDay(1);
        }

        if (inicio.isAfter(fim)) {
            throw new ValidacaoException(Map.of("fim", "A data final não pode ser anterior à data inicial."));
        }

        return repository.findByDataBetweenOrderByDataDescIdDesc(inicio, fim).stream()
                .map(DespesaDTO::de)
                .toList();
    }

    public Optional<DespesaDTO> buscarPorId(Integer id) {
        return repository.findById(id).map(DespesaDTO::de);
    }

    /** Valores e rótulos do enum, na ordem em que foram declarados (RN08). */
    public List<TipoDespesaDTO> listarTipos() {
        return Arrays.stream(TipoDespesa.values()).map(TipoDespesaDTO::de).toList();
    }

    @Transactional
    public DespesaDTO criar(DespesaRequestDTO dados) {
        validar(dados);
        Despesa d = new Despesa();
        copiar(dados, d);
        return DespesaDTO.de(repository.saveAndFlush(d));
    }

    /** Vazio se a despesa não existir (404 no controller). */
    @Transactional
    public Optional<DespesaDTO> atualizar(Integer id, DespesaRequestDTO dados) {
        Optional<Despesa> existente = repository.findById(id);
        if (existente.isEmpty()) {
            return Optional.empty();
        }
        validar(dados);
        Despesa d = existente.get();
        copiar(dados, d);
        // saveAndFlush para o @UpdateTimestamp já voltar preenchido na resposta
        return Optional.of(DespesaDTO.de(repository.saveAndFlush(d)));
    }

    /** Exclusão física (RN14). Devolve false se a despesa não existir. */
    @Transactional
    public boolean excluir(Integer id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }

    // --- Regras que o Bean Validation não cobre ---

    private void validar(DespesaRequestDTO dados) {
        Map<String, String> erros = new LinkedHashMap<>();

        // RN05: descrição obrigatória quando o tipo for OUTROS
        if (dados.tipo() == TipoDespesa.OUTROS && textoLimpo(dados.descricao()) == null) {
            erros.put("descricao", "A descrição é obrigatória quando o tipo for Outros.");
        }

        // RN07: data não pode ser futura (no fuso de São Paulo)
        if (dados.data() != null && dados.data().isAfter(hoje())) {
            erros.put("data", "A data da despesa não pode ser futura.");
        }

        if (!erros.isEmpty()) {
            throw new ValidacaoException(erros);
        }
    }

    private static void copiar(DespesaRequestDTO dados, Despesa d) {
        d.setNome(textoLimpo(dados.nome()));
        d.setDescricao(textoLimpo(dados.descricao()));
        d.setData(dados.data());
        d.setTipo(dados.tipo());
        d.setQuantidade(dados.quantidade());
        // O @Digits já garantiu no máximo 2 casas: aqui só padroniza 120 → 120.00, sem arredondar
        d.setValorUnitario(dados.valorUnitario().setScale(2, RoundingMode.UNNECESSARY));
    }

    /** Tira os espaços das pontas; texto vazio vira null. */
    private static String textoLimpo(String texto) {
        if (texto == null) {
            return null;
        }
        String limpo = texto.trim();
        return limpo.isEmpty() ? null : limpo;
    }
}
