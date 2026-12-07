package app.kanso.data

import java.text.Normalizer

/**
 * Una voce della guida della calcolatrice: spiegazione, formule e, se c'è, un esempio da provare.
 * [example] è scritto come lo vuole [calculate] (punto per i decimali), con gli angoli in gradi.
 */
data class GuideTopic(val title: String, val text: String, val formulas: List<String> = emptyList(), val example: String? = null, val keywords: String = "")

/** Un capitolo della guida; [id] sceglie l'icona. */
data class GuideSection(val id: String, val title: String, val subtitle: String, val topics: List<GuideTopic>)

/** Minuscolo e senza accenti, per cercare "unita" e trovare "unità". */
private fun fold(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Le voci che contengono tutte le parole di [query], in titolo, testo, formule o parole chiave; col loro capitolo. */
fun searchGuide(query: String): List<Pair<GuideSection, GuideTopic>> {
    val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return CalcGuide.flatMap { s -> s.topics.map { s to it } }.filter { (s, t) ->
        val hay = fold(listOf(s.title, t.title, t.text, t.keywords, t.formulas.joinToString(" ")).joinToString(" "))
        words.all { it in hay }
    }.sortedByDescending { (_, t) -> words.count { it in fold(t.title) } }
}

val CalcGuide = listOf(
    GuideSection("base", "Operazioni di base", "Le quattro operazioni, l'ordine dei calcoli e le parentesi", listOf(
        GuideTopic("Addizione e sottrazione", "Il tasto + somma, il tasto − sottrae. L'ordine dei numeri da sommare non conta: 3 + 5 = 5 + 3.",
            example = "1250+380−99", keywords = "somma differenza piu meno"),
        GuideTopic("Moltiplicazione e divisione", "× moltiplica, ÷ divide. Dividere per zero non si può: la calcolatrice non dà risultato. Tra un numero e una parentesi la moltiplicazione è sottintesa: 2(3 + 1) = 8.",
            example = "2(3+1)÷4", keywords = "per diviso prodotto quoziente"),
        GuideTopic("L'ordine delle operazioni", "Prima le parentesi, poi potenze e radici, poi × e ÷, infine + e −, da sinistra a destra. Il meno davanti a una potenza vale dopo la potenza.",
            listOf("2 + 3 × 4 = 14", "(2 + 3) × 4 = 20", "−3² = −9   ·   (−3)² = 9"), "2+3×4", "precedenza priorita"),
        GuideTopic("Parentesi", "Il tasto ( ) apre o chiude da solo: chiude se c'è una parentesi aperta e subito prima c'è un numero, altrimenti apre. Quelle lasciate aperte si chiudono da sole alla fine.",
            example = "(12+8)×(5−2)"),
        GuideTopic("Numeri negativi", "Il tasto − all'inizio, dopo una parentesi aperta o dopo × ÷ ^ scrive un numero negativo.",
            listOf("meno per meno = più", "meno per più = meno"), "5×−3", "segno negativo"),
        GuideTopic("Proporzioni e regola del tre", "In a : b = c : x il termine che manca è x = b × c ÷ a. Se 3 kg costano 7,50 €, 5 kg costano 7,50 × 5 ÷ 3 = 12,50 €.",
            listOf("a : b = c : x   →   x = b × c ÷ a"), "7.5×5÷3", "proporzione regola del tre"),
        GuideTopic("Frazioni e decimali", "Una frazione è una divisione: 3/4 = 3 ÷ 4 = 0,75. Per sommare frazioni chiudile tra parentesi.",
            listOf("a/b + c/d = (a × d + b × c) ÷ (b × d)"), "(1÷2)+(1÷3)", "frazione decimale numeratore denominatore"),
        GuideTopic("Media", "La media aritmetica è la somma dei valori diviso quanti sono.",
            listOf("media = (a + b + c) ÷ 3"), "(7+8+6.5)÷3", "media voti statistica"),
    )),
    GuideSection("percent", "Percentuali", "Sconti, aumenti, IVA e variazioni", listOf(
        GuideTopic("Il tasto %", "Divide per 100 il numero prima: 20% = 0,2. Così 80 × 20% è il 20% di 80.",
            listOf("x% di N = N × x ÷ 100"), "80×20%", "percentuale per cento"),
        GuideTopic("Sconto", "Il prezzo scontato è il prezzo per (1 − sconto). 120 € con il 25% di sconto costano 90 €.",
            listOf("scontato = prezzo × (1 − sconto%)", "risparmio = prezzo × sconto%"), "120×(1−25%)", "saldi ribasso"),
        GuideTopic("Aumento e IVA", "Il prezzo aumentato è il prezzo per (1 + aumento). Con l'IVA al 22% si moltiplica per 1,22; per togliere l'IVA (scorporo) si divide per 1,22.",
            listOf("100 + IVA 22% = 100 × 1,22 = 122", "122 IVA compresa = 122 ÷ 1,22 = 100 + IVA"), "100×(1+22%)", "iva scorporo aumento rincaro tasse"),
        GuideTopic("Variazione percentuale", "Di quanto è cambiato un valore, in percentuale: la differenza divisa per il valore di partenza, per 100.",
            listOf("variazione = (nuovo − vecchio) ÷ vecchio × 100"), "(100−80)÷80×100", "crescita calo differenza"),
        GuideTopic("Che percentuale è", "Una parte sul totale, in percentuale: 15 su 60 sono il 25%.",
            listOf("percentuale = parte ÷ totale × 100"), "15÷60×100"),
        GuideTopic("Il totale da una percentuale", "Se 30 è il 20% di qualcosa, il totale è 30 ÷ 20% = 150.",
            listOf("totale = parte ÷ percentuale%"), "30÷20%"),
    )),
    GuideSection("power", "Potenze e radici", "Esponenti, radici e numeri molto grandi", listOf(
        GuideTopic("Potenze", "aⁿ è a moltiplicato per sé stesso n volte. Si scrive col tasto ^ tra i tasti Funzioni; con Inv il tasto √ diventa x², il quadrato.",
            listOf("aⁿ × aᵐ = aⁿ⁺ᵐ", "aⁿ ÷ aᵐ = aⁿ⁻ᵐ", "(aⁿ)ᵐ = aⁿ·ᵐ", "a⁰ = 1", "a⁻ⁿ = 1 ÷ aⁿ"), "2^10", "esponente elevato quadrato cubo"),
        GuideTopic("Radice quadrata", "√a è il numero che moltiplicato per sé stesso dà a. Esiste solo per i numeri non negativi.",
            listOf("√16 = 4", "√(a × b) = √a × √b", "√(a²) = a, se a ≥ 0"), "√(144)", "radice quadrata"),
        GuideTopic("Radice cubica e n-esima", "La radice n-esima è la potenza con esponente 1/n: ³√27 = 27^(1 ÷ 3) = 3.",
            listOf("ⁿ√a = a^(1 ÷ n)"), "27^(1÷3)", "radice cubica"),
        GuideTopic("Notazione scientifica", "I numeri molto grandi o molto piccoli si scrivono a × 10ⁿ. La calcolatrice li mostra come 1E+15, cioè 1 × 10¹⁵.",
            listOf("300.000.000 = 3 × 10⁸", "0,0005 = 5 × 10⁻⁴"), "3×10^8", "esponenziale e+"),
    )),
    GuideSection("combo", "Calcolo combinatorio", "Fattoriale, combinazioni e probabilità", listOf(
        GuideTopic("Fattoriale", "n! è il prodotto dei numeri da 1 a n: conta i modi di mettere in fila n oggetti. 0! vale 1.",
            listOf("5! = 1 × 2 × 3 × 4 × 5 = 120", "n! = n × (n − 1)!"), "5!", "fattoriale permutazioni"),
        GuideTopic("Combinazioni", "Quanti gruppi di k elementi si possono scegliere tra n, se l'ordine non conta. Le cinquine con 6 numeri su 90 sono più di 622 milioni.",
            listOf("C(n, k) = n! ÷ (k! × (n − k)!)"), "90!÷(6!×84!)", "lotto superenalotto gruppi"),
        GuideTopic("Disposizioni", "Gruppi di k elementi tra n in cui l'ordine conta: i podi possibili con 10 corridori sono 720.",
            listOf("D(n, k) = n! ÷ (n − k)!"), "10!÷7!", "ordine classifica"),
        GuideTopic("Probabilità", "Casi favorevoli diviso casi possibili. Fare 6 con un dado: 1 su 6, circa il 16,7%.",
            listOf("P = favorevoli ÷ possibili", "eventi indipendenti: P(A e B) = P(A) × P(B)"), "1÷6×100", "probabilita dado moneta"),
    )),
    GuideSection("log", "Logaritmi ed esponenziali", "ln, log, eˣ e interesse composto", listOf(
        GuideTopic("Logaritmo in base 10 (log)", "log a è l'esponente da dare a 10 per ottenere a: log 1000 = 3.",
            listOf("log 10 = 1", "log 1 = 0"), "log(1000)", "logaritmo decimale"),
        GuideTopic("Logaritmo naturale (ln)", "Il logaritmo in base e, il numero di Nepero (circa 2,71828): ln e = 1.",
            example = "ln(e)", keywords = "nepero naturale"),
        GuideTopic("Proprietà dei logaritmi", "Trasformano prodotti in somme. Il logaritmo in qualsiasi base si ottiene con ln: log₂ 8 = ln 8 ÷ ln 2 = 3.",
            listOf("log(a × b) = log a + log b", "log(a ÷ b) = log a − log b", "log(aⁿ) = n × log a", "log_b(a) = ln a ÷ ln b"), "ln(8)÷ln(2)", "cambio di base"),
        GuideTopic("Esponenziali eˣ e 10ˣ", "Con Inv il tasto ln diventa eˣ e log diventa 10ˣ: sono le loro funzioni inverse.",
            listOf("e^(ln a) = a", "10^(log a) = a"), "e^(2)", "esponenziale"),
        GuideTopic("Interesse composto", "Un capitale che rende r all'anno, reinvestito per n anni. 1.000 € al 3% per 10 anni diventano circa 1.343,92 €.",
            listOf("finale = C × (1 + r)ⁿ"), "1000×(1+3%)^10", "investimento capitale tasso rendimento banca"),
    )),
    GuideSection("trig", "Trigonometria", "Angoli, seno, coseno e tangente", listOf(
        GuideTopic("Gradi e radianti", "Il tasto Deg/Rad tra le Funzioni sceglie l'unità degli angoli; in alto a destra si vede quella in uso.",
            listOf("180° = π rad", "radianti = gradi × π ÷ 180", "gradi = radianti × 180 ÷ π"), "30×π÷180", "deg rad angolo"),
        GuideTopic("Seno, coseno e tangente", "Nel triangolo rettangolo: il seno è il cateto opposto all'angolo diviso l'ipotenusa, il coseno il cateto adiacente diviso l'ipotenusa, la tangente l'opposto diviso l'adiacente.",
            listOf("sin²α + cos²α = 1", "tan α = sin α ÷ cos α"), "sin(30)", "sin cos tan seno coseno tangente"),
        GuideTopic("Valori notevoli", "Gli angoli che tornano più spesso.",
            listOf("sin 30° = 1/2   ·   cos 30° = √3/2", "sin 45° = cos 45° = √2/2", "sin 60° = √3/2   ·   cos 60° = 1/2", "tan 45° = 1   ·   sin 90° = 1"), "cos(60)"),
        GuideTopic("Funzioni inverse", "Con Inv i tasti diventano sin⁻¹, cos⁻¹ e tan⁻¹: dal rapporto ridanno l'angolo. sin⁻¹(0,5) = 30°.",
            example = "asin(0.5)", keywords = "arcoseno arcocoseno arcotangente inv"),
        GuideTopic("Triangoli qualsiasi", "Il teorema dei seni e quello del coseno (Carnot) risolvono anche i triangoli non rettangoli.",
            listOf("a ÷ sin α = b ÷ sin β = c ÷ sin γ", "c² = a² + b² − 2ab × cos γ"), "√(3^2+4^2−2×3×4×cos(60))", "carnot teorema dei seni"),
    )),
    GuideSection("plane", "Geometria piana", "Aree e perimetri delle figure", listOf(
        GuideTopic("Teorema di Pitagora", "In un triangolo rettangolo il quadrato dell'ipotenusa è la somma dei quadrati dei cateti.",
            listOf("c = √(a² + b²)", "a = √(c² − b²)"), "√(3^2+4^2)", "ipotenusa cateto triangolo rettangolo"),
        GuideTopic("Quadrato", "Lato l.", listOf("P = 4 × l", "A = l²", "diagonale = l × √2"), "5^2", "area perimetro"),
        GuideTopic("Rettangolo", "Base b e altezza h.", listOf("P = 2 × (b + h)", "A = b × h", "diagonale = √(b² + h²)"), "8×5", "area perimetro"),
        GuideTopic("Triangolo", "Lati a, b, c, base b e altezza h. Con la formula di Erone l'area si ricava dai soli lati; p è il semiperimetro.",
            listOf("P = a + b + c", "A = b × h ÷ 2", "A = √(p × (p − a) × (p − b) × (p − c))"), "√(6×(6−3)×(6−4)×(6−5))", "erone area perimetro semiperimetro"),
        GuideTopic("Triangolo equilatero", "Tre lati uguali, l.", listOf("h = l × √3 ÷ 2", "A = l² × √3 ÷ 4"), "6^2×√3÷4", "area altezza"),
        GuideTopic("Cerchio e circonferenza", "Raggio r, diametro d. π vale circa 3,14159.",
            listOf("C = 2 × π × r", "A = π × r²", "d = 2 × r"), "π×5^2", "area circonferenza raggio diametro pi greco"),
        GuideTopic("Settore circolare", "La fetta di cerchio con angolo α al centro, in gradi.",
            listOf("arco = 2 × π × r × α ÷ 360", "A = π × r² × α ÷ 360"), "π×4^2×90÷360", "arco spicchio"),
        GuideTopic("Trapezio", "Base maggiore B, base minore b, altezza h.", listOf("A = (B + b) × h ÷ 2"), "(10+6)×4÷2", "area"),
        GuideTopic("Parallelogramma", "Base b, altezza h, lati a e b.", listOf("A = b × h", "P = 2 × (a + b)"), "7×3", "area perimetro"),
        GuideTopic("Rombo", "Diagonale maggiore D, minore d, lato l.", listOf("A = D × d ÷ 2", "P = 4 × l", "l = √((D ÷ 2)² + (d ÷ 2)²)"), "8×6÷2", "area perimetro diagonali"),
        GuideTopic("Poligono regolare", "n lati uguali di lunghezza l; l'apotema è la distanza dal centro al lato.",
            listOf("P = n × l", "A = P × apotema ÷ 2", "somma degli angoli interni = (n − 2) × 180°"), "(6−2)×180", "esagono pentagono ottagono apotema"),
    )),
    GuideSection("solid", "Geometria solida", "Volumi e superfici dei solidi", listOf(
        GuideTopic("Cubo", "Spigolo l.", listOf("V = l³", "S = 6 × l²", "diagonale = l × √3"), "4^3", "volume superficie"),
        GuideTopic("Parallelepipedo", "Spigoli a, b, c.", listOf("V = a × b × c", "S = 2 × (ab + bc + ac)", "diagonale = √(a² + b² + c²)"), "2×3×4", "volume superficie scatola"),
        GuideTopic("Sfera", "Raggio r.", listOf("V = 4 ÷ 3 × π × r³", "S = 4 × π × r²"), "4÷3×π×3^3", "volume superficie palla"),
        GuideTopic("Cilindro", "Raggio di base r, altezza h.", listOf("V = π × r² × h", "S laterale = 2 × π × r × h", "S totale = 2 × π × r × (r + h)"), "π×2^2×10", "volume superficie"),
        GuideTopic("Cono", "Raggio di base r, altezza h, apotema a.", listOf("V = π × r² × h ÷ 3", "a = √(r² + h²)", "S laterale = π × r × a"), "π×3^2×4÷3", "volume superficie apotema"),
        GuideTopic("Piramide", "Area di base Ab, altezza h.", listOf("V = Ab × h ÷ 3", "S laterale = perimetro di base × apotema ÷ 2"), "5^2×9÷3", "volume"),
        GuideTopic("Prisma", "Area di base Ab, altezza h.", listOf("V = Ab × h", "S laterale = perimetro di base × h"), "12×5", "volume superficie"),
    )),
    GuideSection("units", "Unità di misura", "Conversioni di lunghezze, pesi, volumi, temperature e altro", listOf(
        GuideTopic("Prefissi", "Davanti a un'unità moltiplicano il suo valore.",
            listOf("tera T = 10¹²   ·   giga G = 10⁹", "mega M = 1.000.000   ·   kilo k = 1.000", "etto h = 100   ·   deca da = 10", "deci d = 0,1   ·   centi c = 0,01", "milli m = 0,001   ·   micro µ = 0,000001"),
            keywords = "kilo mega giga milli micro centi"),
        GuideTopic("Lunghezza", "L'unità è il metro (m).",
            listOf("1 km = 1.000 m", "1 m = 10 dm = 100 cm = 1.000 mm", "1 pollice = 2,54 cm", "1 piede = 30,48 cm", "1 iarda = 0,9144 m", "1 miglio = 1,609 km", "1 miglio nautico = 1,852 km"),
            "5×2.54", "metri centimetri chilometri pollici piedi miglia inch"),
        GuideTopic("Superficie", "L'unità è il metro quadrato (m²): ogni passo di unità vale × 100.",
            listOf("1 m² = 100 dm² = 10.000 cm²", "1 km² = 1.000.000 m²", "1 ettaro = 10.000 m²", "1 ara = 100 m²", "1 acro ≈ 4.047 m²"),
            "3.5×10000", "area metri quadri ettari"),
        GuideTopic("Volume e capacità", "L'unità è il metro cubo (m³): ogni passo di unità vale × 1.000. Un litro è un decimetro cubo.",
            listOf("1 m³ = 1.000 l", "1 dm³ = 1 l   ·   1 cm³ = 1 ml", "1 l = 10 dl = 100 cl = 1.000 ml", "1 gallone USA ≈ 3,785 l", "1 pinta UK ≈ 0,568 l"),
            "2×3.785", "litri metri cubi millilitri galloni"),
        GuideTopic("Massa e peso", "L'unità è il chilogrammo (kg).",
            listOf("1 t = 1.000 kg   ·   1 quintale = 100 kg", "1 kg = 10 hg = 1.000 g", "1 g = 1.000 mg", "1 libbra ≈ 453,6 g", "1 oncia ≈ 28,35 g"),
            "10×0.4536", "chili grammi etti tonnellate libbre once"),
        GuideTopic("Tempo", "L'unità è il secondo (s). Le ore non sono decimali: 1 h 30 min = 1,5 h.",
            listOf("1 min = 60 s   ·   1 h = 3.600 s", "1 giorno = 24 h = 1.440 min", "1 settimana = 168 h", "1 anno = 365 giorni (366 se bisestile)", "minuti = ore decimali × 60"),
            "2.75×60", "ore minuti secondi giorni"),
        GuideTopic("Temperatura", "Celsius (°C), Fahrenheit (°F) e Kelvin (K).",
            listOf("°F = °C × 9 ÷ 5 + 32", "°C = (°F − 32) × 5 ÷ 9", "K = °C + 273,15"), "(100−32)×5÷9", "gradi celsius fahrenheit kelvin"),
        GuideTopic("Velocità", "In metri al secondo (m/s) o chilometri orari (km/h).",
            listOf("km/h = m/s × 3,6", "m/s = km/h ÷ 3,6", "1 nodo = 1,852 km/h", "1 mph ≈ 1,609 km/h"), "100÷3.6", "nodi miglia orarie"),
        GuideTopic("Consumi", "Chilometri con un litro, o litri per 100 km.",
            listOf("l/100 km = 100 ÷ (km/l)", "km/l = 100 ÷ (l/100 km)"), "100÷18", "auto benzina carburante"),
        GuideTopic("Dati informatici", "1 byte sono 8 bit. I prefissi decimali vanno per 1.000; quelli binari (KiB, MiB, GiB) per 1.024.",
            listOf("1 KB = 1.000 byte   ·   1 KiB = 1.024 byte", "1 MB = 1.000 KB   ·   1 GB = 1.000 MB", "1 TB = 1.000 GB", "MB/s = Mbit/s ÷ 8"), "100÷8", "byte bit megabyte gigabyte velocita internet"),
        GuideTopic("Energia e potenza", "Energia in joule (J) o kilowattora (kWh); potenza in watt (W) o cavalli (CV).",
            listOf("1 kWh = 3,6 MJ", "1 kcal ≈ 4,184 kJ", "1 CV ≈ 735,5 W", "1 kW ≈ 1,36 CV"), "150×0.7355", "calorie cavalli kilowatt bolletta"),
        GuideTopic("Angoli", "Un giro intero è 360°. Gradi, primi e secondi vanno per 60, come le ore.",
            listOf("1 giro = 360° = 2π rad", "1° = 60′ = 3.600″", "gradi decimali = gradi + primi ÷ 60 + secondi ÷ 3600"), "41+54÷60+30÷3600", "gradi primi secondi radianti coordinate"),
    )),
)
