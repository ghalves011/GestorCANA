import '../../../core/network/json_helpers.dart';
import 'endereco.dart';

/// Mirrors backend entity Jogador (table `jogador`). Position/status/foot
/// values are plain strings on the backend (no formal enums) — kept as
/// case-insensitive-tolerant strings here too rather than Dart enums, to
/// avoid silently dropping values the backend accepts but this app doesn't
/// know about yet.
class Jogador {
  Jogador({
    this.id,
    required this.nome,
    this.apelido,
    this.cpf,
    this.rg,
    this.dataNascimento,
    this.dataAdmissao,
    this.telefone,
    this.telefoneEmergencia,
    this.contatoEmergencia,
    this.posicao,
    this.nivel = 50,
    this.padrinhoId,
    this.estaSuspenso = false,
    this.estaAutorizado = true,
    this.mensalidadeEmDia = true,
    this.numCamisa,
    this.golsIniciais = 0,
    this.cAmarelosIniciais = 0,
    this.cVermelhosIniciais = 0,
    this.ativo = true,
    Endereco? endereco,
  }) : endereco = endereco ?? Endereco.vazio();

  int? id;
  String nome;
  String? apelido;
  String? cpf;
  String? rg;
  DateTime? dataNascimento;
  DateTime? dataAdmissao;
  String? telefone;
  String? telefoneEmergencia;

  /// Quem atender no telefone de emergência (ex.: "Maria (esposa)"); até 60 caracteres.
  String? contatoEmergencia;
  String? posicao;
  int nivel;
  int? padrinhoId;
  bool estaSuspenso;
  bool estaAutorizado;
  bool mensalidadeEmDia;
  int? numCamisa;
  int golsIniciais;
  int cAmarelosIniciais;
  int cVermelhosIniciais;

  /// false = excluído com histórico (inativado). Só vem da API; não vai no
  /// toJson — reativar é pelo endpoint próprio.
  bool ativo;
  Endereco endereco;

  /// Derived client-side too, matching the backend's transient `status`
  /// getter (Suspenso/Ativo from estaSuspenso).
  String get status => estaSuspenso ? 'Suspenso' : 'Ativo';

  /// Preferred display name: apelido if set, else nome (matches
  /// FormatadorUtil.formatarDescricaoJogador's nickname-first rule).
  String get nomeExibir => (apelido != null && apelido!.trim().isNotEmpty) ? apelido!.trim() : nome;

  factory Jogador.novo() => Jogador(nome: '', endereco: Endereco.vazio());

  factory Jogador.fromJson(Map<String, dynamic> json) {
    final dynamic enderecoJson = json['endereco'];
    return Jogador(
      id: json['id'] as int?,
      nome: (json['nome'] as String?) ?? '',
      apelido: json['apelido'] as String?,
      cpf: json['cpf'] as String?,
      rg: json['rg'] as String?,
      dataNascimento: parseFlexibleDate(json['dataNascimento']),
      dataAdmissao: parseFlexibleDate(json['dataAdmissao']),
      telefone: json['telefone'] as String?,
      telefoneEmergencia: json['telefoneEmergencia'] as String?,
      contatoEmergencia: json['contatoEmergencia'] as String?,
      posicao: json['posicao'] as String?,
      nivel: parseFlexibleInt(json['nivel'], fallback: 50),
      padrinhoId: json['padrinhoId'] as int?,
      estaSuspenso: parseFlexibleBool(json['estaSuspenso']),
      estaAutorizado: json['estaAutorizado'] == null ? true : parseFlexibleBool(json['estaAutorizado']),
      mensalidadeEmDia: json['mensalidadeEmDia'] == null ? true : parseFlexibleBool(json['mensalidadeEmDia']),
      numCamisa: json['numCamisa'] as int?,
      golsIniciais: parseFlexibleInt(json['golsIniciais']),
      cAmarelosIniciais: parseFlexibleInt(json['cAmarelosIniciais']),
      cVermelhosIniciais: parseFlexibleInt(json['cVermelhosIniciais']),
      ativo: json['ativo'] == null ? true : parseFlexibleBool(json['ativo']),
      endereco: enderecoJson is Map<String, dynamic> ? Endereco.fromJson(enderecoJson) : Endereco.vazio(),
    );
  }

  Map<String, dynamic> toJson() {
    return <String, dynamic>{
      'id': id,
      'nome': nome,
      'apelido': apelido,
      'cpf': cpf,
      'rg': rg,
      'dataNascimento': toDateOnlyString(dataNascimento),
      'dataAdmissao': toDateOnlyString(dataAdmissao),
      'telefone': telefone,
      'telefoneEmergencia': telefoneEmergencia,
      // Sempre manda a chave: "" quando vazio. Sem a chave (ou null) a API mantém
      // o contato que está no banco; "" é o que limpa.
      'contatoEmergencia': contatoEmergencia ?? '',
      'posicao': posicao,
      'nivel': nivel,
      'padrinhoId': padrinhoId,
      'estaSuspenso': estaSuspenso,
      'estaAutorizado': estaAutorizado,
      'mensalidadeEmDia': mensalidadeEmDia,
      'numCamisa': numCamisa,
      'golsIniciais': golsIniciais,
      'cAmarelosIniciais': cAmarelosIniciais,
      'cVermelhosIniciais': cVermelhosIniciais,
      'endereco': endereco.toJson(),
    };
  }
}
