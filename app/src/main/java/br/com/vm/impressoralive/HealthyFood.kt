package br.com.vm.impressoralive

import java.text.Normalizer

data class HealthyFood(
    val name: String,
    val emoji: String,
    val vitamins: String,
    val bodyPart: String,
    val benefit: String,
    val aliases: List<String> = emptyList()
)

object HealthyFoods {
    val all = listOf(
        HealthyFood("Banana", "🍌", "Vitamina B6 e C", "Músculos e coração", "Dá energia e ajuda a evitar cãibras, pelo potássio."),
        HealthyFood("Maçã", "🍎", "Vitamina C", "Intestino e coração", "As fibras ajudam a digestão e o colesterol."),
        HealthyFood("Laranja", "🍊", "Vitamina C", "Imunidade e pele", "Ajuda o corpo a se defender e a produzir colágeno."),
        HealthyFood("Limão", "🍋", "Vitamina C", "Imunidade", "Ajuda na defesa do corpo e na absorção do ferro."),
        HealthyFood("Abacate", "🥑", "Vitaminas E, K e B6", "Coração e cérebro", "Gorduras boas que cuidam do coração."),
        HealthyFood("Morango", "🍓", "Vitamina C", "Pele e imunidade", "Antioxidante que protege as células."),
        HealthyFood("Mamão", "🧡", "Vitaminas A e C", "Intestino e olhos", "Ajuda a digestão e a saúde da visão."),
        HealthyFood("Manga", "🥭", "Vitaminas A e C", "Olhos e pele", "Boa para a visão e para a imunidade."),
        HealthyFood("Melancia", "🍉", "Vitaminas A e C", "Rins e hidratação", "Muita água, ajuda a hidratar o corpo."),
        HealthyFood("Abacaxi", "🍍", "Vitamina C", "Digestão", "A bromelina ajuda a digerir os alimentos."),
        HealthyFood("Uva", "🍇", "Vitaminas C e K", "Coração", "Antioxidantes que protegem os vasos sanguíneos."),
        HealthyFood("Pera", "🍐", "Vitamina C", "Intestino", "Fibras que ajudam o intestino a funcionar."),
        HealthyFood("Kiwi", "🥝", "Vitamina C", "Imunidade e intestino", "Um dos alimentos com mais vitamina C."),
        HealthyFood("Cenoura", "🥕", "Vitamina A", "Olhos e pele", "O betacaroteno é importante para a visão."),
        HealthyFood("Brócolis", "🥦", "Vitaminas C e K", "Ossos e imunidade", "Ajuda os ossos e a defesa do corpo.", listOf("brocolis")),
        HealthyFood("Espinafre", "🥬", "Vitaminas A, C e K", "Sangue e olhos", "Tem ferro e protege a visão."),
        HealthyFood("Tomate", "🍅", "Vitaminas A e C", "Coração e pele", "O licopeno protege as células."),
        HealthyFood("Batata-doce", "🍠", "Vitamina A", "Olhos e energia", "Energia boa e importante para a visão.", listOf("batata doce")),
        HealthyFood("Abóbora", "🎃", "Vitamina A", "Olhos e imunidade", "Betacaroteno para visão e defesa do corpo.", listOf("abobora")),
        HealthyFood("Beterraba", "🫜", "Vitamina B9 (folato)", "Sangue e coração", "Ajuda a circulação e a pressão arterial."),
        HealthyFood("Alho", "🧄", "Vitamina B6 e C", "Imunidade e coração", "Ajuda a defesa do corpo e a circulação."),
        HealthyFood("Cebola", "🧅", "Vitamina C", "Imunidade", "Antioxidantes que ajudam a defesa do corpo."),
        HealthyFood("Pepino", "🥒", "Vitamina K", "Hidratação e pele", "Muita água, refresca e hidrata."),
        HealthyFood("Alface", "🥬", "Vitaminas A e K", "Ossos e olhos", "Leve, com fibras e água."),
        HealthyFood("Couve", "🥬", "Vitaminas A, C e K", "Ossos e sangue", "Muito cálcio e ferro para o corpo."),
        HealthyFood("Ovo", "🥚", "Vitaminas D, B12 e A", "Músculos e cérebro", "Proteína completa para construir o corpo."),
        HealthyFood("Leite", "🥛", "Vitamina D e cálcio", "Ossos e dentes", "Cálcio para ossos e dentes fortes."),
        HealthyFood("Peixe", "🐟", "Vitamina D e ômega-3", "Cérebro e coração", "Gordura boa para memória e coração.", listOf("salmao", "salmão", "sardinha", "atum")),
        HealthyFood("Frango", "🍗", "Vitaminas B6 e B12", "Músculos", "Proteína magra para os músculos."),
        HealthyFood("Feijão", "🫘", "Vitamina B9 e ferro", "Sangue e músculos", "Ferro e proteína vegetal para o corpo.", listOf("feijao")),
        HealthyFood("Lentilha", "🫘", "Vitamina B9 e ferro", "Sangue e intestino", "Fibras e ferro, energia que dura."),
        HealthyFood("Aveia", "🌾", "Vitaminas do complexo B", "Intestino e coração", "Fibras que ajudam colesterol e digestão."),
        HealthyFood("Arroz integral", "🍚", "Vitaminas do complexo B", "Energia e intestino", "Mais fibras que o arroz branco.", listOf("arroz")),
        HealthyFood("Castanha", "🌰", "Vitamina E e selênio", "Cérebro e imunidade", "Gorduras boas e antioxidantes.", listOf("castanha do para", "nozes", "amendoim")),
        HealthyFood("Azeite", "🫒", "Vitamina E", "Coração", "Gordura boa que protege o coração.", listOf("azeite de oliva")),
        HealthyFood("Iogurte", "🍶", "Vitamina B12 e cálcio", "Intestino e ossos", "Bactérias boas para o intestino.", listOf("iogurte natural")),
        HealthyFood("Mel", "🍯", "Vitaminas do complexo B", "Garganta e energia", "Energia rápida; use com moderação."),
        HealthyFood("Gengibre", "🫚", "Vitamina B6", "Digestão e imunidade", "Ajuda enjoo e inflamações."),
        HealthyFood("Cúrcuma", "💛", "Curcumina", "Articulações", "Anti-inflamatório natural.", listOf("curcuma", "acafrao", "açafrão")),
        HealthyFood("Chia", "🌱", "Ômega-3 e fibras", "Intestino e coração", "Fibras que dão saciedade."),
        HealthyFood("Linhaça", "🌱", "Ômega-3", "Coração e intestino", "Gordura boa e fibras.", listOf("linhaca")),
        HealthyFood("Quinoa", "🌾", "Vitaminas do complexo B", "Músculos", "Proteína vegetal completa."),
        HealthyFood("Milho", "🌽", "Vitaminas B1 e B9", "Energia e olhos", "Energia e antioxidantes para a visão."),
        HealthyFood("Ervilha", "🫛", "Vitaminas C e K", "Músculos e ossos", "Proteína vegetal e fibras."),
        HealthyFood("Coco", "🥥", "Vitaminas do complexo B", "Energia e hidratação", "Água de coco hidrata; polpa com moderação.", listOf("agua de coco", "água de coco"))
    )

    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    fun findInComment(comment: String): HealthyFood? {
        val text = " " + normalize(comment) + " "
        return all
            .flatMap { food ->
                (listOf(food.name) + food.aliases).flatMap { term ->
                    val n = normalize(term)
                    listOf(n to food, (n + "s") to food, (n + "es") to food)
                }
            }
            .filter { (term, _) -> text.contains(" $term ") || text.contains(" $term,") || text.contains(" $term.") || text.contains(" $term!") }
            .maxByOrNull { it.first.length }
            ?.second
    }
}

object CommentFilter {
    private val greetings = setOf(
        "oi", "ola", "olá", "bom dia", "boa tarde", "boa noite", "obrigado", "obrigada",
        "valeu", "legal", "top", "show", "parabens", "parabéns", "amem", "amém",
        "boa", "muito bom", "gostei", "eu", "sim", "nao", "não", "kkk", "rsrs"
    )
    fun isGreeting(comment: String): Boolean =
        comment.trim().lowercase().trim('.', '!', '?', ',') in greetings
}
