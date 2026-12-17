package com.wifiauditor.core.password

/**
 * Listas embutidas e pequenas, usadas exclusivamente para análise local.
 * Nenhuma senha digitada pelo usuário é adicionada a estas listas ou persistida.
 */
object Wordlists {
    val commonPasswords: List<String> = listOf(
        "123456", "password", "12345678", "qwerty", "123456789", "12345", "1234", "111111", "1234567", "dragon",
        "123123", "baseball", "abc123", "football", "monkey", "letmein", "696969", "shadow", "master", "666666",
        "qwertyuiop", "123321", "mustang", "1234567890", "michael", "654321", "superman", "1qaz2wsx", "7777777", "121212",
        "000000", "qazwsx", "123qwe", "killer", "trustno1", "jordan", "jennifer", "zxcvbnm", "asdfgh", "hunter",
        "buster", "soccer", "harley", "batman", "andrew", "tigger", "sunshine", "iloveyou", "2000", "charlie",
        "robert", "thomas", "hockey", "ranger", "daniel", "starwars", "klaster", "112233", "george", "computer",
        "michelle", "jessica", "pepper", "1111", "zxcvbn", "555555", "11111111", "131313", "freedom", "777777",
        "pass", "maggie", "159753", "aaaaaa", "ginger", "princess", "joshua", "cheese", "amanda", "summer",
        "love", "ashley", "nicole", "chelsea", "biteme", "matthew", "access", "yankees", "987654321", "dallas",
        "austin", "thunder", "taylor", "matrix", "admin", "admin123", "welcome", "passw0rd", "password1", "password123",
        "senha", "senha123", "senha1234", "mudar123", "brasil", "brasil123", "flamengo", "corinthians", "palmeiras", "saopaulo",
        "vasco", "gremio", "cruzeiro", "santos", "botafogo", "fluminense", "internacional", "atletico", "amor", "familia",
        "jesus", "deus", "deusefiel", "jesuscristo", "minhasenha", "internet", "wifi", "wifi1234", "wifi12345", "casa",
        "casa1234", "minhacasa", "12345678910", "102030", "10203040", "1020304050", "abcd1234", "q1w2e3r4", "q1w2e3r4t5", "1q2w3e4r",
        "1q2w3e4r5t", "asdf1234", "zaq12wsx", "!@#$%^&*", "aa123456", "qwe123", "a123456", "123abc", "senhawifi", "naotem",
        "visitante", "convidado", "guest", "guest123", "default", "router", "netgear", "linksys", "tplink", "dlink",
        "changeme", "secret", "root", "toor", "administrator", "user", "test", "teste", "teste123", "88888888",
        "99999999", "00000000", "12341234", "11223344", "87654321", "qwerty123", "iloveyou1", "princesa", "carolina", "gabriel",
    )

    val commonSet: Set<String> = commonPasswords.toSet()

    /** Palavras frequentes (pt/en) usadas por ataques de dicionário com regras de mutação. */
    val dictionaryWords: List<String> = listOf(
        "senha", "password", "amor", "love", "casa", "home", "familia", "family", "brasil", "brazil", "deus", "jesus",
        "maria", "joao", "jose", "ana", "pedro", "lucas", "julia", "rafael", "bruno", "felipe", "gabriel", "mateus",
        "futebol", "football", "soccer", "flamengo", "corinthians", "palmeiras", "santos", "gremio", "vasco", "cruzeiro",
        "internet", "wifi", "rede", "network", "router", "modem", "admin", "master", "dragon", "monkey", "shadow",
        "sunshine", "princess", "princesa", "welcome", "bemvindo", "computer", "computador", "summer", "verao", "inverno",
        "winter", "spring", "primavera", "outono", "flower", "flor", "angel", "anjo", "star", "estrela", "sol", "lua",
        "moon", "sun", "baby", "bebe", "cachorro", "gato", "dog", "cat", "tiger", "tigre", "lion", "leao", "batman",
        "superman", "matrix", "hello", "ola", "teste", "test", "secret", "segredo", "minha", "minhacasa", "escritorio",
        "office", "empresa", "company", "loja", "store", "cliente", "visitante", "convidado", "guest", "trabalho", "work",
        "escola", "school", "universidade", "music", "musica", "game", "jogo", "playstation", "xbox", "nintendo",
        "orange", "banana", "chocolate", "coffee", "cafe", "pizza", "money", "dinheiro", "freedom", "liberdade",
        "qwerty", "asdf", "zxcv", "abc", "abcd", "vida", "life", "feliz", "happy", "sorte", "lucky", "forever", "sempre",
    )

    val dictionarySet: Set<String> = dictionaryWords.toSet()

    val keyboardRows: List<String> = listOf(
        "1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm", "qazwsxedcrfvtgbyhnujmikolp", "1qaz2wsx3edc4rfv5tgb6yhn7ujm8ik9ol0p",
    )
}
