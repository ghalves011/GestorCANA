class Temporada {
  Temporada({this.id, required this.ano, this.status});

  int? id;
  int ano;

  /// "VIGENTE" ou "ENCERRADA", vindo da API. Null num ano que ainda não existe lá.
  String? status;

  bool get vigente => status == 'VIGENTE';

  /// Temporada encerrada é somente leitura para partidas, lances e presença (RN02).
  bool get encerrada => status == 'ENCERRADA';

  /// Texto do filtro: "2027 (vigente)", "2026 (encerrada)" ou só o ano.
  String get rotulo => vigente ? '$ano (vigente)' : (encerrada ? '$ano (encerrada)' : '$ano');

  factory Temporada.fromJson(Map<String, dynamic> json) {
    return Temporada(id: json['id'] as int?, ano: json['ano'] as int, status: json['status'] as String?);
  }

  Map<String, dynamic> toJson() => <String, dynamic>{
        'id': id,
        'ano': ano,
        if (status != null) 'status': status,
      };

  @override
  String toString() => 'Temporada $ano';
}
