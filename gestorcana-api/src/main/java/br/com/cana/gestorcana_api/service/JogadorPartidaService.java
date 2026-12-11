package br.com.cana.gestorcana_api.service;

import br.com.cana.gestorcana_api.entity.JogadorPartida;
import br.com.cana.gestorcana_api.repository.JogadorPartidaRepository;
import br.com.cana.gestorcana_api.repository.JogadorRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class JogadorPartidaService {

    private final JogadorPartidaRepository jpRepository;

    @Autowired
    private JogadorRepository jogadorRepository;

    private final CartoesVigentesService cartoesVigentesService;
    private final RegraTemporada regraTemporada;

    @Autowired
    public JogadorPartidaService(JogadorPartidaRepository jpRepository, JogadorRepository jogadorRepository,
            CartoesVigentesService cartoesVigentesService, RegraTemporada regraTemporada) {
        this.jpRepository = jpRepository;
        this.jogadorRepository = jogadorRepository;
        this.cartoesVigentesService = cartoesVigentesService;
        this.regraTemporada = regraTemporada;
    }

    @Transactional
    public JogadorPartida salvar(JogadorPartida jp) {
        if (jp == null)
            return null;
        // Confere a partida em que o registro já está E a de destino: não dá para
        // tirar uma presença de temporada encerrada nem levar uma para lá (RN02)
        buscarPorId(jp.getId()).ifPresent(gravado -> regraTemporada.exigirPartidaAberta(gravado.getPartidaId()));
        regraTemporada.exigirPartidaAberta(jp.getPartidaId());
        return jpRepository.save(jp);
    }

    // Regra: Adicionar um gol
    @Transactional
    public JogadorPartida adicionarGol(JogadorPartida jp) {
        if (jp == null)
            return null;
        regraTemporada.exigirPartidaAberta(jp.getPartidaId());

        if (jp.getCartaoVermelho() != null && jp.getCartaoVermelho() > 0) {
            System.out.println("⚠️ Jogador expulso não pode marcar gol!");
            return jp;
        }

        int golsAtuais = jp.getGols() != null ? jp.getGols() : 0;
        jp.setGols(golsAtuais + 1);
        return jpRepository.save(jp);
    }

    // Regra: Controle de cartões
    @Transactional
    public String aplicarCartaoAmarelo(JogadorPartida jp) {
        if (jp == null)
            return "Erro: Estatística não informada.";
        regraTemporada.exigirPartidaAberta(jp.getPartidaId());

        int amarelosAtuais = jp.getCartaoAmarelo() != null ? jp.getCartaoAmarelo() : 0;
        jp.setCartaoAmarelo(amarelosAtuais + 1);
        String mensagem = "Cartão amarelo aplicado.";

        if (jp.getCartaoAmarelo() >= 2) {
            jp.setCartaoVermelho(1);
            mensagem = "Jogador expulso pelo segundo amarelo!";
        }
        jpRepository.save(jp);

        // 🌟 Verifica o acúmulo do jogador na temporada vigente (RN12). Se esta partida não
        // está entre as da vigente, ela é de temporada encerrada e não gera suspensão
        List<JogadorPartida> historico = cartoesVigentesService.buscarAtuacoes(jp.getJogadorId());
        boolean partidaConta = historico.stream().anyMatch(h -> jp.getPartidaId().equals(h.getPartidaId()));
        int totalAmarelos = historico.stream()
                .mapToInt(h -> h.getCartaoAmarelo() != null ? h.getCartaoAmarelo() : 0)
                .sum();

        if (partidaConta && totalAmarelos >= 3) {
            jogadorRepository.findById(jp.getJogadorId()).ifPresent(j -> {
                j.setEstaSuspenso(true);
                j.setStatus("Suspenso");
                jogadorRepository.save(j);
            });
            mensagem += " Jogador atingiu 3 amarelos e está suspenso!";
        }

        return mensagem;
    }

    @Transactional
    public boolean registrarSubstituicao(Integer saiId, Integer entraId) {
        Optional<JogadorPartida> optSai = jpRepository.findById(saiId);
        Optional<JogadorPartida> optEntra = jpRepository.findById(entraId);

        if (optSai.isPresent() && optEntra.isPresent()) {
            JogadorPartida sai = optSai.get();
            JogadorPartida entra = optEntra.get();
            regraTemporada.exigirPartidaAberta(sai.getPartidaId());
            regraTemporada.exigirPartidaAberta(entra.getPartidaId());

            sai.setStatus("SUBSTITUIDO");
            entra.setStatus("TITULAR");

            jpRepository.save(sai);
            jpRepository.save(entra);
            return true;
        }
        return false;
    }

    public List<JogadorPartida> listarPorPartida(Integer partidaId) {
        if (partidaId == null)
            return List.of();
        return jpRepository.findByPartidaId(partidaId);
    }

    public Optional<JogadorPartida> buscarPorId(Integer id) {
        if (id == null)
            return Optional.empty();
        return jpRepository.findById(id);
    }

    public List<JogadorPartida> listarTodos() {
        return jpRepository.findAll();
    }

    @Transactional
    public boolean deletar(Integer id) {
        Optional<JogadorPartida> gravado = buscarPorId(id);
        if (gravado.isEmpty()) {
            return false;
        }
        regraTemporada.exigirPartidaAberta(gravado.get().getPartidaId());
        jpRepository.deleteById(id);
        return true;
    }
}