package cc.vulpfm.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 1.46: Arabic EPG titles (real translation, no English left in the Arabic guide).
 *  beIN's Arabic endpoint gives Arabic categories but English match/team names, so a
 *  large dictionary (teams, players, competitions, programmes) plus regex rules
 *  translate every title; any Latin word left is transliterated to Arabic letters.
 *  Mojibake (double-encoded) titles are repaired first. The English guide is untouched. */
final class EpgAr {
    private static final Map<String, String> TEAMS = new HashMap<>();
    private static final Map<String, String> PHRASES = new HashMap<>();
    private static final Pattern[] TEAM_RX;
    private static final String[] TEAM_VAL;
    private static final Pattern[] PHRASE_RX;
    private static final String[] PHRASE_VAL;
    private static final Pattern[] RULE_RX;
    private static final String[] RULE_REP;
    private static final Pattern[] TRANS_RX;
    private static final String[] TRANS_VAL;
    private static final Pattern ARABIC = Pattern.compile("[\\u0600-\\u06FF]");
    private static final Pattern LATIN = Pattern.compile("[A-Za-z]");
    private static final Pattern LATIN_WORD = Pattern.compile("[A-Za-z][A-Za-z'\\-\\.]*");
    private static final Pattern CODE = Pattern.compile("\\(([A-Za-z]{3})\\)");

    private static final Map<String, String> CODES = new HashMap<>();
    static {
        CODES.put("ITA", "إيطاليا");
        CODES.put("GER", "ألمانيا");
        CODES.put("POL", "بولندا");
        CODES.put("CZE", "التشيك");
        CODES.put("FIN", "فنلندا");
        CODES.put("GBR", "بريطانيا");
        CODES.put("ESA", "السلفادور");
        CODES.put("CRO", "كرواتيا");
        CODES.put("ARG", "الأرجنتين");
        CODES.put("ESP", "إسبانيا");
        CODES.put("CAN", "كندا");
        CODES.put("BRA", "البرازيل");
        CODES.put("CHN", "الصين");
        CODES.put("FRA", "فرنسا");
        CODES.put("USA", "أمريكا");
        CODES.put("AUS", "أستراليا");
        CODES.put("JPN", "اليابان");
        CODES.put("SRB", "صربيا");
        CODES.put("RUS", "روسيا");
        CODES.put("DEN", "الدنمارك");
        CODES.put("SWE", "السويد");
        CODES.put("NOR", "النرويج");
        CODES.put("NED", "هولندا");
        CODES.put("BEL", "بلجيكا");
        CODES.put("SUI", "سويسرا");
        CODES.put("AUT", "النمسا");
        CODES.put("GRE", "اليونان");
        CODES.put("TUR", "تركيا");
        CODES.put("EGY", "مصر");
        CODES.put("MAR", "المغرب");
        CODES.put("TUN", "تونس");
        CODES.put("ALG", "الجزائر");
        CODES.put("KSA", "السعودية");
        CODES.put("QAT", "قطر");
        CODES.put("UAE", "الإمارات");
        CODES.put("IRI", "إيران");
    }

    private static final String[][] REGEX = {
        {"(?i)\\s+(?:vs\\.?|@)\\s+", " ضد "},
        {"(?i)\\s+x\\s+", " ضد "},
        {"(?i)\\bWeek\\s*\\.?\\s*(\\d+)", "الجولة \\1"},
        {"(?i)\\bMatchday\\s*\\.?\\s*(\\d+)", "الجولة \\1"},
        {"(?i)\\bMD\\.?\\s*(\\d+)", "الجولة \\1"},
        {"(?i)\\bJ\\.?\\s*(\\d+)\\b", "الجولة \\1"},
        {"(?i)\\bRound\\s*(\\d+)", "الدور \\1"},
        {"(?i)\\b(?:EP?|Ep)\\.?\\s*(\\d+)\\b", "الحلقة \\1"},
        {"(?i)\\bE(\\d+)\\b", "الحلقة \\1"},
        {"(?i)\\bDay\\s*(\\d+)", "اليوم \\1"},
        {"(?i)\\bClass\\s*(\\d+)", "الفئة \\1"},
        {"(?i)\\bFinals\\s*(\\d+)", "النهائي \\1"},
        {"(?i)\\bFinal Week\\s*(\\d+)", "الأسبوع النهائي \\1"},
        {"(?i)\\bSeason\\s*(\\d+)", "الموسم \\1"},
        {"(?i)\\bSeason\\s*(\\d{4})", "الموسم \\1"},
        {"(?i)\\bThe\\s+", " "},
        {"(?i)\\bRound\\b", "الدور"},
        {"(?i)\\bHighlights\\b", "ملخصات"},
        {"(?i)\\bHighlight\\b", "ملخص"},
        {"(?i)\\bReview\\b", "مراجعة"},
        {"(?i)\\bPreview\\b", "استعراض"},
        {"(?i)\\bShow\\b", "برنامج"},
        {"(?i)\\bMagazine\\b", "مجلة"},
        {"(?i)\\bInterview\\b", "مقابلة"},
        {"(?i)\\bFinal\\b", "النهائي"},
        {"(?i)\\bFinals\\b", "النهائيات"},
        {"(?i)\\bDraw\\b", "قرعة"},
        {"(?i)\\bLive\\b", "مباشر"},
        {"(?i)\\bExclusive\\b", "حصري"},
        {"(?i)\\bCoverage\\b", "تغطية"},
        {"(?i)\\bPremium\\b", "أبرز"},
        {"(?i)\\bSporting Events\\b", "الأحداث الرياضية"},
        {"(?i)\\s+-\\s+", " - "},
        {"\\s*/\\s*", " / "},
        {"\\s*\\|\\s*", " - "},
        {"\\s+", " "},
    };

    private static final String[][] TRANS = {
        {"tch", "تش"},
        {"sch", "ش"},
        {"ch", "تش"},
        {"sh", "ش"},
        {"kh", "خ"},
        {"gh", "غ"},
        {"th", "ث"},
        {"dh", "ذ"},
        {"ph", "ف"},
        {"ck", "ك"},
        {"qu", "كو"},
        {"ou", "و"},
        {"oo", "و"},
        {"ee", "ي"},
        {"ea", "ي"},
        {"ai", "اي"},
        {"ay", "اي"},
        {"ei", "اي"},
        {"ey", "اي"},
        {"au", "او"},
        {"aw", "او"},
        {"aa", "ا"},
        {"ii", "ي"},
        {"uu", "و"},
        {"ya", "يا"},
        {"yu", "يو"},
        {"a", "ا"},
        {"b", "ب"},
        {"c", "ك"},
        {"d", "د"},
        {"e", "ي"},
        {"f", "ف"},
        {"g", "غ"},
        {"h", "ه"},
        {"i", "ي"},
        {"j", "ج"},
        {"k", "ك"},
        {"l", "ل"},
        {"m", "م"},
        {"n", "ن"},
        {"o", "و"},
        {"p", "ب"},
        {"q", "ق"},
        {"r", "ر"},
        {"s", "س"},
        {"t", "ت"},
        {"u", "و"},
        {"v", "ف"},
        {"w", "و"},
        {"x", "كس"},
        {"y", "ي"},
        {"z", "ز"}
    };

    static {
        TEAMS.put("Borussia Monchengladbach", "بوروسيا مونشنغلادباخ");
        TEAMS.put("La St Pierre de Milizac", "سان بيير دي ميليزاك");
        TEAMS.put("Brighton & Hove Albion", "برايتون");
        TEAMS.put("Olympique de Marseille", "مارسيليا");
        TEAMS.put("Deportivo de La Coruña", "ديبورتيفو لاكورونيا");
        TEAMS.put("Lens Us Reipertswiller", "لانس");
        TEAMS.put("Emirates Detroit Lions", "ديترويت ليونز");
        TEAMS.put("Ariana Sanchez Fallada", "أريانا سانشيز فايادا");
        TEAMS.put("Universitatea Craiova", "كرايوفا");
        TEAMS.put("Golden State Warriors", "غولدن ستايت ووريورز");
        TEAMS.put("Deportivo de A Coruña", "ديبورتيفو لاكورونيا");
        TEAMS.put("CD Primeiro de Agosto", "بريميرو دي أغوستو");
        TEAMS.put("Inter Club d'Escaldes", "إنتر إسكالديس");
        TEAMS.put("West Bromwich Albion", "وست بروميتش ألبيون");
        TEAMS.put("Union Saint-Gilloise", "سان جيلواز");
        TEAMS.put("United Arab Emirates", "الإمارات");
        TEAMS.put("Los Angeles Chargers", "لوس أنجلوس تشارجرز");
        TEAMS.put("St Pierre De Milizac", "سان بيير دي ميليزاك");
        TEAMS.put("Andrea Ustero Prieto", "أندريا أوستيرو برييتو");
        TEAMS.put("Sheffield Wednesday", "شيفيلد ونزداي");
        TEAMS.put("Paris Saint-Germain", "باريس سان جيرمان");
        TEAMS.put("Olympique Marseille", "مارسيليا");
        TEAMS.put("Eintracht Frankfurt", "آينتراخت فرانكفورت");
        TEAMS.put("Istanbul Basaksehir", "باشاك شهير");
        TEAMS.put("San Francisco 49ers", "سان فرانسيسكو 49");
        TEAMS.put("Racing de Santander", "راسينغ سانتاندير");
        TEAMS.put("Corendon Alanyaspor", "ألانيا سبور");
        TEAMS.put("Singida Black Stars", "سينغيدا بلاك ستارز");
        TEAMS.put("Heart of Midlothian", "هارت أوف ميدلوثيان");
        TEAMS.put("Philadelphia Eagles", "فيلادلفيا إيغلز");
        TEAMS.put("Atlanta Dream Hawks", "أتلانتا دريم هوكس");
        TEAMS.put("Kristina Mladenovic", "كريستينا ملادينوفيتش");
        TEAMS.put("Olympique Lyonnais", "ليون");
        TEAMS.put("Esperance de Tunis", "الترجي التونسي");
        TEAMS.put("Espérance de Tunis", "الترجي التونسي");
        TEAMS.put("Atlético Petroleos", "بترو أتلتيكو");
        TEAMS.put("Egnatia Rrogozhinë", "إغناتيا");
        TEAMS.put("Atlético de Madrid", "أتلتيكو مدريد");
        TEAMS.put("Atletico de Madrid", "أتلتيكو مدريد");
        TEAMS.put("Lyon OU vs Auxerre", "ليون أو يو");
        TEAMS.put("Gabriela Dabrowski", "غابرييلا دابروفسكي");
        TEAMS.put("Manchester United", "مانشستر يونايتد");
        TEAMS.put("Tottenham Hotspur", "توتنهام");
        TEAMS.put("Nottingham Forest", "نوتنغهام فورست");
        TEAMS.put("Borussia Dortmund", "بوروسيا دورتموند");
        TEAMS.put("Mamelodi Sundowns", "ماميلودي صنداونز");
        TEAMS.put("Red Star Belgrade", "النجم الأحمر");
        TEAMS.put("Slovan Bratislava", "سلوفان براتيسلافا");
        TEAMS.put("Charlton Athletic", "تشارلتون أثلتيك");
        TEAMS.put("Preston North End", "بريستون");
        TEAMS.put("AS Real de Bamako", "ريال باماكو");
        TEAMS.put("Las Vegas Raiders", "لاس فيغاس ريدرز");
        TEAMS.put("Minnesota Vikings", "مينيسوتا فايكنغز");
        TEAMS.put("Charlotte Hornets", "شارلوت هورنتس");
        TEAMS.put("Newcastle United", "نيوكاسل يونايتد");
        TEAMS.put("Sheffield United", "شيفيلد يونايتد");
        TEAMS.put("Bayer Leverkusen", "باير ليفركوزن");
        TEAMS.put("Wydad Casablanca", "الوداد");
        TEAMS.put("Lincoln Red Imps", "لينكولن ريد إيمبس");
        TEAMS.put("Shakhtar Donetsk", "شاختار دونيتسك");
        TEAMS.put("Los Angeles Rams", "لوس أنجلوس رامز");
        TEAMS.put("Blackburn Rovers", "بلاكبيرن روفرز");
        TEAMS.put("Sable-sur-Sarthe", "سابل سور سارت");
        TEAMS.put("Elan-lacq-Orthez", "إيلان لورثيز");
        TEAMS.put("AS Maniema Union", "مانييما يونيون");
        TEAMS.put("Borac Banja Luka", "بوراتس بانيا لوكا");
        TEAMS.put("Cleveland Browns", "كليفلاند براونز");
        TEAMS.put("Seattle Seahawks", "سياتل سي هوكس");
        TEAMS.put("Portland Blazers", "بورتلاند ترايل بلايزرز");
        TEAMS.put("Sacramento Kings", "ساكرامنتو كينغز");
        TEAMS.put("Alexander Zverev", "ألكسندر زفيريف");
        TEAMS.put("Karolina Muchova", "كارولينا موتشوفا");
        TEAMS.put("Harri Heliovaara", "هاري هيليوفارا");
        TEAMS.put("Franco Stupaczuk", "فرانكو ستوباتشوك");
        TEAMS.put("Atletico Madrid", "أتلتيكو مدريد");
        TEAMS.put("Atlético Madrid", "أتلتيكو مدريد");
        TEAMS.put("Athletic Bilbao", "أتلتيك بلباو");
        TEAMS.put("Real Valladolid", "بلد الوليد");
        TEAMS.put("Manchester City", "مانشستر سيتي");
        TEAMS.put("West Ham United", "وست هام يونايتد");
        TEAMS.put("AFC Bournemouth", "بورنموث");
        TEAMS.put("Crewe Alexandra", "كرو ألكسندرا");
        TEAMS.put("Sporting Lisbon", "سبورتينغ لشبونة");
        TEAMS.put("Etoile du Sahel", "النجم الساحلي");
        TEAMS.put("Raja Casablanca", "الرجاء");
        TEAMS.put("Birmingham City", "بيرمينغهام سيتي");
        TEAMS.put("Stade Bordelais", "ستاد بوردو");
        TEAMS.put("Çaykur Rizespor", "ريزه سبور");
        TEAMS.put("Al Ahli Tripoli", "الأهلي طرابلس");
        TEAMS.put("New York Giants", "نيويورك جاينتس");
        TEAMS.put("Houston Rockets", "هيوستن روكتس");
        TEAMS.put("Toronto Raptors", "تورونتو رابتورز");
        TEAMS.put("Maja Chwalinska", "مايا تشفالينسكا");
        TEAMS.put("Marcelo Arevalo", "مارسيلو أريفالو");
        TEAMS.put("Rayo Vallecano", "رايو فاييكانو");
        TEAMS.put("Crystal Palace", "كريستال بالاس");
        TEAMS.put("Leicester City", "ليستر سيتي");
        TEAMS.put("Sporting Braga", "سبورتينغ براغا");
        TEAMS.put("CS Constantine", "قسنطينة");
        TEAMS.put("Kauno Žalgiris", "كاونو جالغيريس");
        TEAMS.put("Czech Republic", "التشيك");
        TEAMS.put("Reipertswiller", "رايبرتسفيلر");
        TEAMS.put("Oberlauterbach", "أوبرلاوترباخ");
        TEAMS.put("Durban City FC", "ديربان سيتي");
        TEAMS.put("Young Africans", "يانغ أفريكانز");
        TEAMS.put("Denver Broncos", "دنفر برونكو");
        TEAMS.put("Denver Nuggets", "دنفر ناغتس");
        TEAMS.put("Flavio Cobolli", "فلافيو كوبولي");
        TEAMS.put("Mirra Andreeva", "ميرا أندرييفا");
        TEAMS.put("Athletic Club", "أتلتيك بلباو");
        TEAMS.put("Real Sociedad", "ريال سوسيداد");
        TEAMS.put("Celta de Vigo", "سيلتا فيغو");
        TEAMS.put("Wolverhampton", "وولفرهامبتون");
        TEAMS.put("West Bromwich", "وست بروميتش");
        TEAMS.put("Saint-Etienne", "سانت إتيان");
        TEAMS.put("Saint-Étienne", "سانت إتيان");
        TEAMS.put("Bayern Munich", "بايرن ميونخ");
        TEAMS.put("FC Nouadhibou", "نواذيبو");
        TEAMS.put("Kaizer Chiefs", "كايزر تشيفز");
        TEAMS.put("CR Belouizdad", "بلوزداد");
        TEAMS.put("Rivers United", "ريفرز يونايتد");
        TEAMS.put("FC Copenhagen", "كوبنهاغن");
        TEAMS.put("Panathinaikos", "باناثينايكوس");
        TEAMS.put("Crvena zvezda", "النجم الأحمر");
        TEAMS.put("Dinamo Zagreb", "دينامو زغرب");
        TEAMS.put("Sparta Prague", "سبارتا براغ");
        TEAMS.put("United States", "الولايات المتحدة");
        TEAMS.put("Coventry City", "كوفنتري سيتي");
        TEAMS.put("Middlesbrough", "ميدلزبره");
        TEAMS.put("Stade Rennais", "رين");
        TEAMS.put("Red Arrows FC", "ريد أروز");
        TEAMS.put("Club Africain", "النادي الأفريقي");
        TEAMS.put("Detroit Lions", "ديترويت ليونز");
        TEAMS.put("Chicago Bears", "شيكاغو بيرز");
        TEAMS.put("Buffalo Bills", "بوفالو بيلز");
        TEAMS.put("Jannik Sinner", "يانيك سينر");
        TEAMS.put("Linda Noskova", "ليندا نوشكوفا");
        TEAMS.put("Luisa Stefani", "لويزا ستيفاني");
        TEAMS.put("Agustin Tapia", "أوغستين تابيا");
        TEAMS.put("Arturo Coello", "أرتورو كوييو");
        TEAMS.put("Franco Stupac", "فرانكو ستوباتشوك");
        TEAMS.put("Stan Wawrinka", "ستان فافرينكا");
        TEAMS.put("Leeds United", "ليدز يونايتد");
        TEAMS.put("Ipswich Town", "إبسويتش تاون");
        TEAMS.put("Salford City", "سالفورد سيتي");
        TEAMS.put("Gaziantep FK", "غازي عنتاب");
        TEAMS.put("Nordsjælland", "نورشيلاند");
        TEAMS.put("Saudi Arabia", "السعودية");
        TEAMS.put("Burkina Faso", "بوركينا فاسو");
        TEAMS.put("South Africa", "جنوب أفريقيا");
        TEAMS.put("Swansea City", "سوانزي سيتي");
        TEAMS.put("Norwich City", "نوريتش سيتي");
        TEAMS.put("Derby County", "ديربي كاونتي");
        TEAMS.put("Peterborough", "بيتربورو");
        TEAMS.put("Valenciennes", "فالنسيان");
        TEAMS.put("ASKO de Kara", "أسكو كارا");
        TEAMS.put("Hajduk Split", "هايدوك سبليت");
        TEAMS.put("Austria Wien", "أوستريا فيينا");
        TEAMS.put("Henry Patten", "هنري باتن");
        TEAMS.put("Thiago Silva", "تياغو سيلفا");
        TEAMS.put("Real Madrid", "ريال مدريد");
        TEAMS.put("Aston Villa", "أستون فيلا");
        TEAMS.put("Bournemouth", "بورنموث");
        TEAMS.put("Southampton", "ساوثهامبتون");
        TEAMS.put("Montpellier", "مونبلييه");
        TEAMS.put("Inter Milan", "إنتر ميلان");
        TEAMS.put("Sporting CP", "سبورتينغ لشبونة");
        TEAMS.put("Galatasaray", "غلطة سراي");
        TEAMS.put("Trabzonspor", "طرابزون سبور");
        TEAMS.put("Al Hilal SC", "الهلال");
        TEAMS.put("Pyramids FC", "بيراميدز");
        TEAMS.put("Iberia 1999", "إيبيريا 1999");
        TEAMS.put("RB Salzburg", "سالزبورغ");
        TEAMS.put("Dynamo Kyiv", "دينامو كييف");
        TEAMS.put("Club Brugge", "كلوب بروج");
        TEAMS.put("Netherlands", "هولندا");
        TEAMS.put("South Korea", "كوريا الجنوبية");
        TEAMS.put("Ivory Coast", "ساحل العاج");
        TEAMS.put("Switzerland", "سويسرا");
        TEAMS.put("Real Oviedo", "ريال أوفييدو");
        TEAMS.put("Kocaelispor", "كوجالي سبور");
        TEAMS.put("Durban City", "ديربان سيتي");
        TEAMS.put("Al-Markhiya", "المرخية");
        TEAMS.put("RSB Berkane", "نهضة بركان");
        TEAMS.put("Midtjylland", "ميتييلاند");
        TEAMS.put("Celta Vigo", "سيلتا فيغو");
        TEAMS.put("Villarreal", "فياريال");
        TEAMS.put("Real Betis", "ريال بيتيس");
        TEAMS.put("Las Palmas", "لاس بالماس");
        TEAMS.put("Valladolid", "بلد الوليد");
        TEAMS.put("Man United", "مانشستر يونايتد");
        TEAMS.put("Sunderland", "سندرلاند");
        TEAMS.put("Strasbourg", "ستراسبورغ");
        TEAMS.put("Pontarlier", "بونتارلييه");
        TEAMS.put("RB Leipzig", "لايبزيغ");
        TEAMS.put("Fiorentina", "فيورنتينا");
        TEAMS.put("Fenerbahce", "فنربخشة");
        TEAMS.put("Fenerbahçe", "فنربخشة");
        TEAMS.put("Basaksehir", "باشاك شهير");
        TEAMS.put("Al Ittihad", "الاتحاد");
        TEAMS.put("Al Gharafa", "الغرافة");
        TEAMS.put("Al Ettifaq", "الاتفاق");
        TEAMS.put("Al Taawoun", "التعاون");
        TEAMS.put("Al Khaleej", "الخليج");
        TEAMS.put("Al Okhdood", "الأخدود");
        TEAMS.put("Al Qadsiah", "القادسية");
        TEAMS.put("MAS de Fès", "المغرب الفاسي");
        TEAMS.put("TP Mazembe", "تي بي مازيمبي");
        TEAMS.put("Al Merrikh", "المريخ");
        TEAMS.put("Belouizdad", "بلوزداد");
        TEAMS.put("CSKA Sofia", "سسكا صوفيا");
        TEAMS.put("Olympiacos", "أولمبياكوس");
        TEAMS.put("AEK Athens", "أيك أثينا");
        TEAMS.put("Anderlecht", "أندرلخت");
        TEAMS.put("Young Boys", "يانغ بويز");
        TEAMS.put("Uzbekistan", "أوزبكستان");
        TEAMS.put("Washington", "واشنطن");
        TEAMS.put("La Corogne", "لاكورونيا");
        TEAMS.put("Bornemouth", "بورنموث");
        TEAMS.put("Luton Town", "لوتون تاون");
        TEAMS.put("Stoke City", "ستوك سيتي");
        TEAMS.put("Portsmouth", "بورتسموث");
        TEAMS.put("St Etienne", "سانت إتيان");
        TEAMS.put("Riviera FC", "ريفييرا");
        TEAMS.put("Vaucresson", "فوكريسون");
        TEAMS.put("Barcelonne", "برشلونة");
        TEAMS.put("Alanyaspor", "ألانيا سبور");
        TEAMS.put("CS Sfaxien", "النادي الصفاقسي");
        TEAMS.put("RS Berkane", "نهضة بركان");
        TEAMS.put("Al Ahly FC", "الأهلي");
        TEAMS.put("Al-Gharafa", "الغرافة");
        TEAMS.put("Mas de Fès", "المغرب الفاسي");
        TEAMS.put("Miami Heat", "ميامي هيت");
        TEAMS.put("Sacramento", "ساكرامنتو");
        TEAMS.put("Lack Bulls", "لاك بولز");
        TEAMS.put("Mate Pavic", "ماتي بافيتش");
        TEAMS.put("Bastareaud", "بستارود");
        TEAMS.put("Mesut Ozil", "مسعود أوزيل");
        TEAMS.put("Montenegro", "الجبل الأسود");
        TEAMS.put("Barcelona", "برشلونة");
        TEAMS.put("Liverpool", "ليفربول");
        TEAMS.put("Tottenham", "توتنهام");
        TEAMS.put("Newcastle", "نيوكاسل");
        TEAMS.put("Brentford", "برينتفورد");
        TEAMS.put("Leicester", "ليستر");
        TEAMS.put("Hull City", "هال سيتي");
        TEAMS.put("Fleetwood", "فليتوود");
        TEAMS.put("Marseille", "مارسيليا");
        TEAMS.put("Stuttgart", "شتوتغارت");
        TEAMS.put("Feyenoord", "فينورد");
        TEAMS.put("Kasimpasa", "قاسم باشا");
        TEAMS.put("Kasımpaşa", "قاسم باشا");
        TEAMS.put("Gaziantep", "غازي عنتاب");
        TEAMS.put("Al Duhail", "الدحيل");
        TEAMS.put("Al Rayyan", "الريان");
        TEAMS.put("Al Shabab", "الشباب");
        TEAMS.put("Al Riyadh", "الرياض");
        TEAMS.put("FAR Rabat", "الجيش الملكي");
        TEAMS.put("USM Alger", "اتحاد الجزائر");
        TEAMS.put("Petroleos", "بترو أتلتيكو");
        TEAMS.put("København", "كوبنهاغن");
        TEAMS.put("Argentina", "الأرجنتين");
        TEAMS.put("Australia", "أستراليا");
        TEAMS.put("Venezuela", "فنزويلا");
        TEAMS.put("Deportivo", "ديبورتيفو");
        TEAMS.put("Castellon", "كاستيون");
        TEAMS.put("Castellón", "كاستيون");
        TEAMS.put("Frosinone", "فروزينوني");
        TEAMS.put("Al-Rayyan", "الريان");
        TEAMS.put("Al-shamal", "الشمال");
        TEAMS.put("Al Shamal", "الشمال");
        TEAMS.put("Esperance", "الترجي");
        TEAMS.put("Cleveland", "كليفلاند");
        TEAMS.put("Charlotte", "شارلوت");
        TEAMS.put("Hanyu Guo", "هانيو غوو");
        TEAMS.put("Espanyol", "إسبانيول");
        TEAMS.put("Valencia", "فالنسيا");
        TEAMS.put("Mallorca", "مايوركا");
        TEAMS.put("Man City", "مانشستر سيتي");
        TEAMS.put("Brighton", "برايتون");
        TEAMS.put("West Ham", "وست هام");
        TEAMS.put("Bradford", "برادفورد");
        TEAMS.put("Paris SG", "باريس سان جيرمان");
        TEAMS.put("Toulouse", "تولوز");
        TEAMS.put("Le Havre", "لوهافر");
        TEAMS.put("Clermont", "كليرمون");
        TEAMS.put("Freiburg", "فرايبورغ");
        TEAMS.put("Juventus", "يوفنتوس");
        TEAMS.put("AC Milan", "ميلان");
        TEAMS.put("Atalanta", "أتالانتا");
        TEAMS.put("Cagliari", "كالياري");
        TEAMS.put("Sassuolo", "ساسولو");
        TEAMS.put("Besiktas", "بشكتاش");
        TEAMS.put("Beşiktaş", "بشكتاش");
        TEAMS.put("Al Hilal", "الهلال");
        TEAMS.put("Al Nassr", "النصر");
        TEAMS.put("Al Fateh", "الفتح");
        TEAMS.put("Al Wehda", "الوحدة");
        TEAMS.put("Al Fayha", "الفيحاء");
        TEAMS.put("Al Hazem", "الحزم");
        TEAMS.put("Pyramids", "بيراميدز");
        TEAMS.put("Wydad AC", "الوداد");
        TEAMS.put("MC Alger", "مولودية الجزائر");
        TEAMS.put("Jablonec", "يابلونيتس");
        TEAMS.put("Salzburg", "سالزبورغ");
        TEAMS.put("Servette", "سيرفيت");
        TEAMS.put("Portugal", "البرتغال");
        TEAMS.put("Cameroon", "الكاميرون");
        TEAMS.put("DR Congo", "الكونغو الديمقراطية");
        TEAMS.put("Colombia", "كولومبيا");
        TEAMS.put("Paraguay", "باراغواي");
        TEAMS.put("Scotland", "اسكتلندا");
        TEAMS.put("Slovakia", "سلوفاكيا");
        TEAMS.put("Slovenia", "سلوفينيا");
        TEAMS.put("Bulgaria", "بلغاريا");
        TEAMS.put("Portland", "بورتلاند");
        TEAMS.put("Millwall", "ميلوول");
        TEAMS.put("Plymouth", "بليموث");
        TEAMS.put("Barnsley", "بارنسلي");
        TEAMS.put("Paris FC", "باريس إف سي");
        TEAMS.put("Castanet", "كاستانيه");
        TEAMS.put("Rizespor", "ريزه سبور");
        TEAMS.put("Simba SC", "سيمبا");
        TEAMS.put("Africain", "الإفريقي");
        TEAMS.put("Al-Arabi", "العربي");
        TEAMS.put("Al Arabi", "العربي");
        TEAMS.put("FC Porto", "بورتو");
        TEAMS.put("Osasuna", "أوساسونا");
        TEAMS.put("Sevilla", "إشبيلية");
        TEAMS.put("Leganes", "ليغانيس");
        TEAMS.put("Leganés", "ليغانيس");
        TEAMS.put("Arsenal", "أرسنال");
        TEAMS.put("Chelsea", "تشيلسي");
        TEAMS.put("Everton", "إيفرتون");
        TEAMS.put("Ipswich", "إبسويتش");
        TEAMS.put("Lorient", "لوريان");
        TEAMS.put("Le Mans", "لومان");
        TEAMS.put("Auxerre", "أوكسير");
        TEAMS.put("Bologna", "بولونيا");
        TEAMS.put("Udinese", "أودينيزي");
        TEAMS.put("Venezia", "فينيسيا");
        TEAMS.put("Benfica", "بنفيكا");
        TEAMS.put("Rangers", "رينجرز");
        TEAMS.put("Al Ahli", "الأهلي");
        TEAMS.put("Al Sadd", "السد");
        TEAMS.put("Al Raed", "الرائد");
        TEAMS.put("Zamalek", "الزمالك");
        TEAMS.put("Raja CA", "الرجاء");
        TEAMS.put("Enyimba", "إنييمبا");
        TEAMS.put("Mjällby", "ميالبيا");
        TEAMS.put("Germany", "ألمانيا");
        TEAMS.put("England", "إنجلترا");
        TEAMS.put("Morocco", "المغرب");
        TEAMS.put("Tunisia", "تونس");
        TEAMS.put("Algeria", "الجزائر");
        TEAMS.put("Bahrain", "البحرين");
        TEAMS.put("Senegal", "السنغال");
        TEAMS.put("Nigeria", "نيجيريا");
        TEAMS.put("Uruguay", "أوروغواي");
        TEAMS.put("Ecuador", "الإكوادور");
        TEAMS.put("Bolivia", "بوليفيا");
        TEAMS.put("Croatia", "كرواتيا");
        TEAMS.put("Denmark", "الدنمارك");
        TEAMS.put("Belgium", "بلجيكا");
        TEAMS.put("Austria", "النمسا");
        TEAMS.put("Czechia", "التشيك");
        TEAMS.put("Ukraine", "أوكرانيا");
        TEAMS.put("Türkiye", "تركيا");
        TEAMS.put("Ireland", "أيرلندا");
        TEAMS.put("Hungary", "المجر");
        TEAMS.put("Romania", "رومانيا");
        TEAMS.put("Atlanta", "أتلانتا");
        TEAMS.put("Almeria", "ألميريا");
        TEAMS.put("Almería", "ألميريا");
        TEAMS.put("Granada", "غرناطة");
        TEAMS.put("Levante", "ليفانتي");
        TEAMS.put("Watford", "واتفورد");
        TEAMS.put("Reading", "ريدينغ");
        TEAMS.put("Wycombe", "ويكمب");
        TEAMS.put("Lyon OU", "ليون أو يو");
        TEAMS.put("Sochaux", "سوشو");
        TEAMS.put("Lannion", "لانيون");
        TEAMS.put("Ligue 2", "الدرجة الثانية الفرنسية");
        TEAMS.put("Ligue 1", "الدوري الفرنسي");
        TEAMS.put("Sfaxien", "الصفاقسي");
        TEAMS.put("Azam FC", "أزام");
        TEAMS.put("Al Ahly", "الأهلي");
        TEAMS.put("Salmiya", "السالمية");
        TEAMS.put("Rejiche", "الرجيش");
        TEAMS.put("Houston", "هيوستن");
        TEAMS.put("Toronto", "تورونتو");
        TEAMS.put("Vitinha", "فيتينيا");
        TEAMS.put("Ngapeth", "نغابيث");
        TEAMS.put("Getafe", "خيتافي");
        TEAMS.put("Málaga", "ملقا");
        TEAMS.put("Malaga", "ملقا");
        TEAMS.put("Alaves", "ألافيس");
        TEAMS.put("Alavés", "ألافيس");
        TEAMS.put("Girona", "جيرونا");
        TEAMS.put("Fulham", "فولهام");
        TEAMS.put("Wolves", "وولفرهامبتون");
        TEAMS.put("Monaco", "موناكو");
        TEAMS.put("Troyes", "تروا");
        TEAMS.put("Nantes", "نانت");
        TEAMS.put("Rennes", "رين");
        TEAMS.put("Angers", "أنجيه");
        TEAMS.put("Bastia", "باستيا");
        TEAMS.put("Napoli", "نابولي");
        TEAMS.put("Torino", "تورينو");
        TEAMS.put("Verona", "هيلاس فيرونا");
        TEAMS.put("Empoli", "إمبولي");
        TEAMS.put("Celtic", "سيلتيك");
        TEAMS.put("Al Ain", "العين");
        TEAMS.put("Al Tai", "الطائي");
        TEAMS.put("Zürich", "زيورخ");
        TEAMS.put("Brazil", "البرازيل");
        TEAMS.put("France", "فرنسا");
        TEAMS.put("Jordan", "الأردن");
        TEAMS.put("Kuwait", "الكويت");
        TEAMS.put("Mexico", "المكسيك");
        TEAMS.put("Canada", "كندا");
        TEAMS.put("Serbia", "صربيا");
        TEAMS.put("Poland", "بولندا");
        TEAMS.put("Sweden", "السويد");
        TEAMS.put("Norway", "النرويج");
        TEAMS.put("Turkey", "تركيا");
        TEAMS.put("Greece", "اليونان");
        TEAMS.put("Russia", "روسيا");
        TEAMS.put("Denver", "دنفر");
        TEAMS.put("Boston", "بوسطن");
        TEAMS.put("Bolton", "بولتون");
        TEAMS.put("Horoya", "هورويا");
        TEAMS.put("AS FAR", "الجيش الملكي");
        TEAMS.put("Qadsia", "القادسية");
        TEAMS.put("Leeds", "ليدز");
        TEAMS.put("Lille", "ليل");
        TEAMS.put("Brest", "بريست");
        TEAMS.put("Reims", "ريمز");
        TEAMS.put("Inter", "إنتر ميلان");
        TEAMS.put("Milan", "ميلان");
        TEAMS.put("Lazio", "لاتسيو");
        TEAMS.put("Genoa", "جنوى");
        TEAMS.put("Lecce", "ليتشي");
        TEAMS.put("Monza", "مونز");
        TEAMS.put("Parma", "بارما");
        TEAMS.put("Porto", "بورتو");
        TEAMS.put("Braga", "براغا");
        TEAMS.put("Damac", "ضمك");
        TEAMS.put("Brann", "بران");
        TEAMS.put("Basel", "بازل");
        TEAMS.put("Spain", "إسبانيا");
        TEAMS.put("Italy", "إيطاليا");
        TEAMS.put("Egypt", "مصر");
        TEAMS.put("Qatar", "قطر");
        TEAMS.put("Yemen", "اليمن");
        TEAMS.put("Japan", "اليابان");
        TEAMS.put("China", "الصين");
        TEAMS.put("Ghana", "غانا");
        TEAMS.put("Chile", "تشيلي");
        TEAMS.put("Wales", "ويلز");
        TEAMS.put("Elche", "إلتشي");
        TEAMS.put("Wigan", "ويغان");
        TEAMS.put("Nancy", "نانسي");
        TEAMS.put("Dinan", "دينان");
        TEAMS.put("Kazma", "كاظمة");
        TEAMS.put("Pafos", "بافوس");
        TEAMS.put("Miami", "ميامي");
        TEAMS.put("Neves", "نيفيز");
        TEAMS.put("Hull", "هال");
        TEAMS.put("Lyon", "ليون");
        TEAMS.put("Nice", "نيس");
        TEAMS.put("Lens", "لانس");
        TEAMS.put("Metz", "ميتز");
        TEAMS.put("Roma", "روما");
        TEAMS.put("Como", "كومو");
        TEAMS.put("Ajax", "أياكس");
        TEAMS.put("Abha", "أبها");
        TEAMS.put("NEOM", "نيوم");
        TEAMS.put("Thun", "ثون");
        TEAMS.put("KuPS", "كوبس");
        TEAMS.put("Gent", "غينت");
        TEAMS.put("PAOK", "باوك");
        TEAMS.put("Iraq", "العراق");
        TEAMS.put("Oman", "عُمان");
        TEAMS.put("Mali", "مالي");
        TEAMS.put("Iran", "إيران");
        TEAMS.put("Peru", "بيرو");
        TEAMS.put("Riga", "ريغا");
        TEAMS.put("PSG", "باريس سان جيرمان");
        TEAMS.put("PSV", "آيندهوفن");
        TEAMS.put("UAE", "الإمارات");
        TEAMS.put("USA", "الولايات المتحدة");
        TEAMS.put("QPR", "كوينز بارك رينجرز");
        TEAMS.put("EST", "الترجي");
        TEAMS.put("AGF", "آرهوس");
        TEAMS.put("OM", "مارسيليا");
        TEAMS.put("OL", "ليون");
        PHRASES.put("beIN SPORTS XTRA For Live And Exclusive Coverage of Premium Sporting Events", "بي إن إكسترا للتغطية المباشرة والحصرية لأبرز الأحداث الرياضية");
        PHRASES.put("Grand Prix Final of the Qatar Equestrian Federation Cup 2026", "النهائي الكبير لكأس الاتحاد القطري للفروسية 2026");
        PHRASES.put("Doc Rse Environnement Sport50 Sport Face Au Climat", "الرياضة في مواجهة المناخ");
        PHRASES.put("UEFA Women's Champions League Knockout Phase Draw", "قرعة دور خروج المغلوب لدوري أبطال أوروبا للسيدات");
        PHRASES.put("Kuwait International Camel Racing Championship", "بطولة الكويت الدولية لسباق الهجن");
        PHRASES.put("The Greatest of All Time 2026 : Season 2 (Ar)", "الأفضل على الإطلاق 2026: الموسم 2");
        PHRASES.put("Vitinha And Neves Ranking Each Other Actions", "فيتينيا ونيفيز يصنّفان تصرفات بعضهما");
        PHRASES.put("Qatar Super Cup 2026-2027 Press Conferences", "المؤتمرات الصحفية لكأس السوبر القطري 2026-2027");
        PHRASES.put("UEFA Women’s Champions League 2026/2027", "دوري أبطال أوروبا للسيدات");
        PHRASES.put("UEFA Women's Champions League 2026/2027", "دوري أبطال أوروبا للسيدات");
        PHRASES.put("Jumping competition against the clock", "منافسة قفز ضد الساعة");
        PHRASES.put("AFC Champions League Elite 2026/2027", "دوري أبطال آسيا للنخبة");
        PHRASES.put("Global Champion League of Riesenbeck", "دوري أبطال العالم ريزنبيك");
        PHRASES.put("Against the clock with Jump off 1.50", "ضد الساعة مع جولة فاصلة 1.50");
        PHRASES.put("Al Shaqab International League 2026", "الدوري الدولي للشقاب 2026");
        PHRASES.put("Coupe de France Hommes - Football", "كأس فرنسا - كرة القدم");
        PHRASES.put("UIM F1H2O World Championship 2026", "بطولة العالم للزوارق السريعة 2026");
        PHRASES.put("Against the clock with a Jump-Off", "ضد الساعة مع جولة فاصلة");
        PHRASES.put("Trendyol Super Lig Highlight 2027", "ملخصات الدوري التركي 2027");
        PHRASES.put("English Premier League 2026/2027", "الدوري الإنجليزي الممتاز");
        PHRASES.put("The Extremes of the 6-Meter LINE", "أقصى درجات خط الستة أمتار");
        PHRASES.put("UEFA Conference League 2026/2027", "دوري المؤتمر الأوروبي");
        PHRASES.put("Liwa International Festival 2026", "مهرجان ليوا الدولي 2026");
        PHRASES.put("FIA World Endurance Championship", "بطولة العالم لتحمل السيارات");
        PHRASES.put("Jumping competition (Two Phases)", "منافسة قفز (مرحلتان)");
        PHRASES.put("UAE - Qatar Super Cup 2026-2027", "كأس السوبر الإماراتي القطري 2026-2027");
        PHRASES.put("FIA European Truck Championship", "بطولة أوروبا للشاحنات");
        PHRASES.put("Against The Clock With Jump Off", "ضد الساعة مع جولة فاصلة");
        PHRASES.put("Against the clock with Jump off", "ضد الساعة مع جولة فاصلة");
        PHRASES.put("Against the clock with Jump-Off", "ضد الساعة مع جولة فاصلة");
        PHRASES.put("FIBA World Basketball (Ar) 2026", "كأس العالم لكرة السلة فيبا 2026");
        PHRASES.put("Invincible 2026 : Season 2 (Ar)", "الذي لا يُقهر 2026: الموسم 2");
        PHRASES.put("English Football League SkyBet", "دوري البطولة الإنجليزية");
        PHRASES.put("Longines Global Champions Tour", "جولة لونجين العالمية للأبطال");
        PHRASES.put("English Premier League 2026/27", "الدوري الإنجليزي الممتاز");
        PHRASES.put("UEFA Conference League 2026/27", "دوري المؤتمر الأوروبي");
        PHRASES.put("CAF Confederations Cup 2026/27", "كأس الكونفدرالية الأفريقية");
        PHRASES.put("FIFA Intercontinental Cup 2026", "كأس القارات للأندية");
        PHRASES.put("Turkish Super League 2026-2027", "الدوري التركي");
        PHRASES.put("H.H.the Father Amirs prix 2026", "جائزة سمو الأمير الأب 2026");
        PHRASES.put("H.H.THE Father Amirs prix 2026", "جائزة سمو الأمير الأب 2026");
        PHRASES.put("NBA Extra - Magazine 2026-2027", "إكسترا دوري كرة السلة الأمريكي - مجلة 2026-2027");
        PHRASES.put("Salon VIP - Magazine 2026-2027", "صالون كبار الشخصيات - مجلة 2026-2027");
        PHRASES.put("Spirit Of Sport Season 12 Ep.2", "روح الرياضة الموسم 12 الحلقة 2");
        PHRASES.put("UEFA Women’s Champions League", "دوري أبطال أوروبا للسيدات");
        PHRASES.put("UEFA Women's Champions League", "دوري أبطال أوروبا للسيدات");
        PHRASES.put("NFL -National Football League", "دوري كرة القدم الأمريكية");
        PHRASES.put("Premier Padel Highlights 2026", "ملخصات باديل النخبة 2026");
        PHRASES.put("UCI BMX Racing World Cup 2026", "كأس العالم لسباق بي إم إكس 2026");
        PHRASES.put("Beach Volleyball Championship", "بطولة الكرة الطائرة الشاطئية");
        PHRASES.put("Serie A Preview Show Magazine", "مجلة برنامج استعراض الدوري الإيطالي");
        PHRASES.put("EPL Match Officials Mic'd Up", "حكام الدوري الإنجليزي على الميكروفون");
        PHRASES.put("Trendyol Super Lig Highlight", "ملخصات الدوري التركي");
        PHRASES.put("UEFA Europa League 2026/2027", "الدوري الأوروبي");
        PHRASES.put("CAF Champions League 2026/27", "دوري أبطال أفريقيا");
        PHRASES.put("Football Américain 2026-2027", "كرة القدم الأمريكية 2026-2027");
        PHRASES.put("La Liga Highlights 2026/2027", "ملخصات الدوري الإسباني 2026/2027");
        PHRASES.put("Sport Confidential (Ar) 2026", "أسرار الرياضة 2026");
        PHRASES.put("UAE Muay Thai Cup 2026-2027", "كأس الإمارات للمواي تاي 2026-2027");
        PHRASES.put("UEL/UECL Magazine 2026/2027", "مجلة الدوري الأوروبي ودوري المؤتمر 2026/2027");
        PHRASES.put("AFC Champions League Elite", "دوري أبطال آسيا للنخبة");
        PHRASES.put("Coupe de la Ligue Anglaise", "كأس الرابطة الإنجليزية");
        PHRASES.put("UEFA Europa League 2026/27", "الدوري الأوروبي");
        PHRASES.put("NBA - BASKETBALL 2026-2027", "دوري كرة السلة الأمريكي 2026-2027");
        PHRASES.put("MLB Plays of the Year 2026", "أفضل لقطات دوري البيسبول الأمريكية 2026");
        PHRASES.put("FIBA World Basketball 2026", "كأس العالم لكرة السلة فيبا 2026");
        PHRASES.put("FIA Formula 2 Championship", "بطولة الفورمولا 2");
        PHRASES.put("EPL Welcome to the Weekend", "مرحبًا بعطلة نهاية الأسبوع");
        PHRASES.put("Inside Fra - This is Paris", "داخل فرنسا - هذه باريس");
        PHRASES.put("Eleven in Arabic (Ar) 2026", "إليفن بالعربية 2026");
        PHRASES.put("FIFA Intercontinental Cup", "كأس القارات للأندية");
        PHRASES.put("French Ligue 1 Highlights", "ملخصات الدوري الفرنسي");
        PHRASES.put("Turkish Super League 2027", "الدوري التركي");
        PHRASES.put("Qatar Super Cup 2026-2027", "كأس السوبر القطري 2026-2027");
        PHRASES.put("Faults & Time 1.50 Meters", "أخطاء ووقت 1.50 متر");
        PHRASES.put("Gentlemen’s Singles Final", "نهائي الفردي للرجال");
        PHRASES.put("Gentlemen's Singles Final", "نهائي الفردي للرجال");
        PHRASES.put("Follow The Flow (Ar) 2026", "تابع التدفق 2026");
        PHRASES.put("Women’s Champions League", "دوري أبطال أوروبا للسيدات");
        PHRASES.put("Women's Champions League", "دوري أبطال أوروبا للسيدات");
        PHRASES.put("National Football League", "دوري كرة القدم الأمريكية");
        PHRASES.put("Premier Padel Highlights", "ملخصات باديل النخبة");
        PHRASES.put("Spanish LaLiga 2026/2027", "الدوري الإسباني");
        PHRASES.put("French Ligue 1 2026/2027", "الدوري الفرنسي");
        PHRASES.put("FIP World Cup Qatar 2026", "كأس العالم للباديل قطر 2026");
        PHRASES.put("Porsche Cup Germany 2026", "كأس بورش ألمانيا 2026");
        PHRASES.put("UECL League phase Review", "مراجعة دور المجموعات لدوري المؤتمر");
        PHRASES.put("The Greatest of All Time", "الأفضل على الإطلاق");
        PHRASES.put("English Football League", "دوري البطولة الإنجليزية");
        PHRASES.put("Carabao Cup 2026 / 2027", "كأس الرابطة الإنجليزية");
        PHRASES.put("Football Américain 2026", "كرة القدم الأمريكية 2026");
        PHRASES.put("Crown Prince Cup Kuwait", "كأس ولي العهد الكويتي");
        PHRASES.put("The Amercias Round 2026", "جولة الأمريكتين 2026");
        PHRASES.put("F PSG Mamelodi Sundowns", "باريس سان جيرمان ماميلودي صنداونز");
        PHRASES.put("EPL Fantasy League Show", "برنامج دوري الخيال الإنجليزي");
        PHRASES.put("UECL Magazine 2026/2027", "مجلة دوري المؤتمر الأوروبي 2026/2027");
        PHRASES.put("Philippe-Chatrier Court", "ملعب فيليب شاترييه");
        PHRASES.put("Gardien Ou Rien Du Tout", "حارس أم لا شيء");
        PHRASES.put("English Premier League", "الدوري الإنجليزي الممتاز");
        PHRASES.put("UEFA Conference League", "دوري المؤتمر الأوروبي");
        PHRASES.put("CAF Confederations Cup", "كأس الكونفدرالية الأفريقية");
        PHRASES.put("Coupe de France Hommes", "كأس فرنسا");
        PHRASES.put("Thiago Silva Interview", "مقابلة تياغو سيلفا");
        PHRASES.put("Spanish LaLiga 2026/27", "الدوري الإسباني");
        PHRASES.put("French Ligue 1 2026/27", "الدوري الفرنسي");
        PHRASES.put("Championnat de Turquie", "الدوري التركي");
        PHRASES.put("Championship 2026/2027", "دوري البطولة الإنجليزية");
        PHRASES.put("ATP Season Review 2026", "مراجعة موسم التنس 2026");
        PHRASES.put("Global Champion League", "دوري أبطال العالم");
        PHRASES.put("Carabao Cup Highlights", "ملخصات كأس الرابطة الإنجليزية");
        PHRASES.put("Stan Wawrinka farewell", "وداع ستان فافرينكا");
        PHRASES.put("UEFA Champions League", "دوري أبطال أوروبا");
        PHRASES.put("MLB Plays of the Year", "أفضل لقطات دوري البيسبول الأمريكية");
        PHRASES.put("EPL The Big Interview", "المقابلة الكبرى للدوري الإنجليزي");
        PHRASES.put("Ligue 1 Weekly Review", "المراجعة الأسبوعية للدوري الفرنسي");
        PHRASES.put("Women's Singles Final", "نهائي الفردي للسيدات");
        PHRASES.put("Women’s Singles Final", "نهائي الفردي للسيدات");
        PHRASES.put("Carabao Cup 2026/2027", "كأس الرابطة الإنجليزية");
        PHRASES.put("25th Arabian Gulf Cup", "كأس الخليج العربي الـ25");
        PHRASES.put("FIBA World Basketball", "كأس العالم لكرة السلة فيبا");
        PHRASES.put("UCL Magazine2026/2027", "مجلة دوري أبطال أوروبا 2026/2027");
        PHRASES.put("Ladies’ Singles Final", "نهائي الفردي للسيدات");
        PHRASES.put("Ladies' Singles Final", "نهائي الفردي للسيدات");
        PHRASES.put("Sporting Segment 2026", "قطاع الرياضة 2026");
        PHRASES.put("Passion Sous Pression", "شغف تحت الضغط");
        PHRASES.put("CAF Champions League", "دوري أبطال أفريقيا");
        PHRASES.put("AFC Champions League", "دوري أبطال آسيا");
        PHRASES.put("Turkish Super League", "الدوري التركي");
        PHRASES.put("Bastareaud - A Point", "بستارود - نقطة");
        PHRASES.put("Intercontinental Cup", "كأس القارات للأندية");
        PHRASES.put("League Two 2026/2027", "الدرجة الثانية الإنجليزية");
        PHRASES.put("BASKETBALL 2026-2027", "كرة السلة 2026-2027");
        PHRASES.put("Qatar Camel Festival", "مهرجان قطر للهجن");
        PHRASES.put("T100 2026 Highlights", "ملخصات بطولة تي 100 2026");
        PHRASES.put("Abu Dhabi Grand Prix", "جائزة أبوظبي الكبرى");
        PHRASES.put("The Amercias GP 2026", "جائزة الأمريكتين الكبرى 2026");
        PHRASES.put("Main Race Qualifying", "تصفيات السباق الرئيسي");
        PHRASES.put("NBA Action 2026/2027", "أحداث دوري كرة السلة الأمريكي 2026/2027");
        PHRASES.put("Goalassimo (Ar) 2026", "غولاسيمو 2026");
        PHRASES.put("FIFA Club World Cup", "كأس العالم للأندية");
        PHRASES.put("FIP World Cup Qatar", "كأس العالم للباديل قطر");
        PHRASES.put("Knockout Phase Draw", "قرعة دور خروج المغلوب");
        PHRASES.put("Men's Singles Final", "نهائي الفردي للرجال");
        PHRASES.put("Men’s Singles Final", "نهائي الفردي للرجال");
        PHRASES.put("Bela: King of Padel", "بيلا: ملك البادل");
        PHRASES.put("Jumping competition", "منافسة قفز");
        PHRASES.put("F1 Japan Grand Prix", "جائزة اليابان الكبرى");
        PHRASES.put("Red Bull Ring Round", "جولة ريد بول رينغ");
        PHRASES.put("Full Time 2026-2027", "وقت كامل 2026-2027");
        PHRASES.put("Motor Sport Mundial", "موتور سبورت مونديال");
        PHRASES.put("Max Power (Ar) 2026", "ماكس باور 2026");
        PHRASES.put("UEFA Europa League", "الدوري الأوروبي");
        PHRASES.put("La Liga Highlights", "ملخصات الدوري الإسباني");
        PHRASES.put("Ligue 1 Highlights", "ملخصات الدوري الفرنسي");
        PHRASES.put("LaLiga Hypermotion", "دوري الدرجة الثانية الإسباني");
        PHRASES.put("Trendyol Super Lig", "الدوري التركي");
        PHRASES.put("FOOTBALL 2026-2027", "كرة القدم 2026-2027");
        PHRASES.put("Football 2026-2027", "كرة القدم 2026-2027");
        PHRASES.put("Handbull World Cup", "كأس العالم لكرة اليد");
        PHRASES.put("Handball World Cup", "كأس العالم لكرة اليد");
        PHRASES.put("Al Shaqab Cup 2026", "كأس الشقاب 2026");
        PHRASES.put("Slovakiaring Round", "جولة سلوفاكيا رينغ");
        PHRASES.put("Oschersleben Round", "جولة أوشرسليبن");
        PHRASES.put("Riesenbeck Jumping", "قفز ريزنبيك");
        PHRASES.put("StarzPLAY Sports 1", "ستارزبلاي سبورتس 1");
        PHRASES.put("StarzPLAY Sports 2", "ستارزبلاي سبورتس 2");
        PHRASES.put("Serie A Highlights", "ملخصات الدوري الإيطالي");
        PHRASES.put("SPORT CONFIDENTIAL", "أسرار الرياضة");
        PHRASES.put("Sport Confidential", "أسرار الرياضة");
        PHRASES.put("Conference League", "دوري المؤتمر الأوروبي");
        PHRASES.put("ATP Season Review", "مراجعة موسم التنس");
        PHRASES.put("UEFA UCL Magazine", "مجلة دوري أبطال أوروبا");
        PHRASES.put("UEL/UECL Magazine", "مجلة الدوري الأوروبي ودوري المؤتمر");
        PHRASES.put("One Friday Fights", "قتال الجمعة");
        PHRASES.put("Against The Clock", "ضد الساعة");
        PHRASES.put("Against the clock", "ضد الساعة");
        PHRASES.put("Championship 2026", "دوري البطولة الإنجليزية");
        PHRASES.put("Ferrari Challenge", "تحدي فيراري");
        PHRASES.put("Brazil Round 2026", "جولة البرازيل 2026");
        PHRASES.put("St Tropez Jumping", "قفز سان تروبيه");
        PHRASES.put("EPL Generation xG", "أجيال الدوري الإنجليزي");
        PHRASES.put("Mid-Season Review", "مراجعة منتصف الموسم");
        PHRASES.put("Magazine Football", "مجلة كرة القدم");
        PHRASES.put("Champions League", "دوري أبطال أوروبا");
        PHRASES.put("Shanghai Jumping", "قفز شنغهاي");
        PHRASES.put("Saudi Pro League", "الدوري السعودي");
        PHRASES.put("Arabian Gulf Cup", "كأس الخليج العربي");
        PHRASES.put("QNB Stars League", "دوري نجوم قطر");
        PHRASES.put("World Judo Tours", "جولات العالم للجودو");
        PHRASES.put("Japan Grand Prix", "جائزة اليابان الكبرى");
        PHRASES.put("Vallelunga Round", "جولة فاليلونغا");
        PHRASES.put("Competition Team", "مسابقة الفرق");
        PHRASES.put("Two-sphase round", "دور مرحلتين");
        PHRASES.put("Opening Ceremony", "حفل الافتتاح");
        PHRASES.put("beIN SPORTS XTRA", "بي إن إكسترا");
        PHRASES.put("UECL MD6 Preview", "استعراض الجولة 6 من دوري المؤتمر");
        PHRASES.put("Freetour La Liga", "جولة الدوري الإسباني");
        PHRASES.put("NBA Action 26/27", "أحداث دوري كرة السلة الأمريكي 2026/27");
        PHRASES.put("Ep 15 Inside Fra", "الحلقة 15 داخل فرنسا");
        PHRASES.put("Golfs Municipaux", "جولف البلديات");
        PHRASES.put("Eleven in Arabic", "إليفن بالعربية");
        PHRASES.put("Special Program:", "برنامج خاص:");
        PHRASES.put("Coupe de France", "كأس فرنسا");
        PHRASES.put("Made in England", "صنع في إنجلترا");
        PHRASES.put("Spirit Of Sport", "روح الرياضة");
        PHRASES.put("BASKETBALL 2026", "كرة السلة 2026");
        PHRASES.put("Qatar Super Cup", "كأس السوبر القطري");
        PHRASES.put("Germany P2 2026", "ألمانيا 2026");
        PHRASES.put("Formula 4 Italy", "فورمولا 4 إيطاليا");
        PHRASES.put("The Amercias GP", "جائزة الأمريكتين الكبرى");
        PHRASES.put("The Americas GP", "جائزة الأمريكتين الكبرى");
        PHRASES.put("Sao Paolo Round", "جولة ساو باولو");
        PHRASES.put("Norisring Round", "جولة نوريسرينغ");
        PHRASES.put("Zandvoort Round", "جولة زاندفورت");
        PHRASES.put("LGCT Grand Prix", "الجائزة الكبرى لجولة الأبطال العالمية");
        PHRASES.put("UECL MD5 Review", "مراجعة الجولة 5 من دوري المؤتمر");
        PHRASES.put("ONE Fight Night", "ليلة القتال");
        PHRASES.put("FOOTBALL REVIEW", "مراجعة كرة القدم");
        PHRASES.put("Follow The Flow", "تابع التدفق");
        PHRASES.put("Premier League", "الدوري الإنجليزي الممتاز");
        PHRASES.put("Spanish LaLiga", "الدوري الإسباني");
        PHRASES.put("French Ligue 1", "الدوري الفرنسي");
        PHRASES.put("EPL Netbusters", "أفضل أهداف الدوري الإنجليزي الممتاز");
        PHRASES.put("EFL Highlights", "ملخصات دوري البطولة الإنجليزية");
        PHRASES.put("Quarter-finals", "ربع النهائي");
        PHRASES.put("Madrid Jumping", "قفز مدريد");
        PHRASES.put("Fast Zone 2026", "فاست زون 2026");
        PHRASES.put("Montreal Round", "جولة مونتريال");
        PHRASES.put("Cannes Jumping", "قفز كان");
        PHRASES.put("London Jumping", "قفز لندن");
        PHRASES.put("Monaco Jumping", "قفز موناكو");
        PHRASES.put("Serial Program", "برنامج");
        PHRASES.put("MARBAT ALFARAS", "مربط الفرس");
        PHRASES.put("TINTEIN W NOSS", "تنترين ونص");
        PHRASES.put("Europa League", "الدوري الأوروبي");
        PHRASES.put("Quarter-final", "ربع النهائي");
        PHRASES.put("Weekly Review", "المراجعة الأسبوعية");
        PHRASES.put("Season Review", "مراجعة الموسم");
        PHRASES.put("Fight Night -", "ليلة القتال");
        PHRASES.put("Gold Standard", "المعيار الذهبي");
        PHRASES.put("This is Paris", "هذه باريس");
        PHRASES.put("Faults & Time", "أخطاء ووقت");
        PHRASES.put("FOOTBALL 2026", "كرة القدم 2026");
        PHRASES.put("Football 2026", "كرة القدم 2026");
        PHRASES.put("Premier Padel", "باديل النخبة");
        PHRASES.put("ADAC-GT4 2026", "أداتش جي تي 4 2026");
        PHRASES.put("Mugello Round", "جولة موغيلو");
        PHRASES.put("Paris Jumping", "قفز باريس");
        PHRASES.put("UECL Magazine", "مجلة دوري المؤتمر الأوروبي");
        PHRASES.put("JAZILAT ALATA", "جزيلة العطاء");
        PHRASES.put("Arab football", "كرة القدم العربية");
        PHRASES.put("Wimbledon 202", "ويمبلدون 202");
        PHRASES.put("Foot Fauteuil", "كرة القدم على الكراسي المتحركة");
        PHRASES.put("UCL Magazine", "مجلة دوري أبطال أوروبا");
        PHRASES.put("Championship", "البطولة");
        PHRASES.put("Super League", "الدوري الممتاز");
        PHRASES.put("Copa del Rey", "كأس ملك إسبانيا");
        PHRASES.put("Coppa Italia", "كأس إيطاليا");
        PHRASES.put("DERBY KUWAIT", "ديربي الكويت");
        PHRASES.put("Feature Race", "السباق الرئيسي");
        PHRASES.put("Ligue 1 Show", "برنامج الدوري الفرنسي");
        PHRASES.put("ALENNA MARMI", "العنة مرمي");
        PHRASES.put("Top 10 Saves", "أفضل 10 تصديات");
        PHRASES.put("Centre Court", "الملعب الرئيسي");
        PHRASES.put("Documentaire", "وثائقي");
        PHRASES.put("Carabao Cup", "كأس الرابطة الإنجليزية");
        PHRASES.put("EPL Catchup", "ملخصات الدوري الإنجليزي");
        PHRASES.put("EPL Stories", "قصص الدوري الإنجليزي");
        PHRASES.put("Round of 16", "دور الـ16");
        PHRASES.put("Semi-finals", "نصف النهائي");
        PHRASES.put("Avant Match", "قبل المباراة");
        PHRASES.put("Apres Match", "بعد المباراة");
        PHRASES.put("Fight Night", "ليلة القتال");
        PHRASES.put("DERBY TUNIS", "ديربي تونس");
        PHRASES.put("Accumulator", "تراكمي");
        PHRASES.put("1.50 Meters", "1.50 متر");
        PHRASES.put("1.40 meters", "1.40 متر");
        PHRASES.put("Master Race", "السباق الرئيسي");
        PHRASES.put("Sprint Race", "سباق السرعة");
        PHRASES.put("EPL Preview", "استعراض الدوري الإنجليزي");
        PHRASES.put("THE REFEREE", "الحكم");
        PHRASES.put("Inside line", "داخل الخط");
        PHRASES.put("French Cup", "كأس فرنسا");
        PHRASES.put("NBA Season", "دوري كرة السلة الأمريكي");
        PHRASES.put("NBA Action", "أحداث دوري كرة السلة الأمريكي");
        PHRASES.put("Semi-final", "نصف النهائي");
        PHRASES.put("Qualifying", "التصفيات");
        PHRASES.put("Highlights", "ملخصات");
        PHRASES.put("Post-match", "بعد المباراة");
        PHRASES.put("Inside Fra", "داخل فرنسا");
        PHRASES.put("Mesut Ozil", "مسعود أوزيل");
        PHRASES.put("Two Phases", "مرحلتان");
        PHRASES.put("Grand Prix", "الجائزة الكبرى");
        PHRASES.put("GRAND PRIX", "الجائزة الكبرى");
        PHRASES.put("Headphones", "سماعات");
        PHRASES.put("Basketball", "كرة السلة");
        PHRASES.put("League Two", "الدرجة الثانية الإنجليزية");
        PHRASES.put("Two-sphase", "مرحلتان");
        PHRASES.put("Practice 1", "التجارب 1");
        PHRASES.put("Practice 2", "التجارب 2");
        PHRASES.put("Practice 3", "التجارب 3");
        PHRASES.put("Bein Story", "حكاية بي إن");
        PHRASES.put("Goalassimo", "غولاسيمو");
        PHRASES.put("Invincible", "الذي لا يُقهر");
        PHRASES.put("Every Goal", "كل هدف");
        PHRASES.put("Gentlemen’", "نهائي الفردي للرجال");
        PHRASES.put("World Cup", "كأس العالم");
        PHRASES.put("Super Lig", "الدوري التركي");
        PHRASES.put("NBA Extra", "إكسترا دوري كرة السلة الأمريكي");
        PHRASES.put("NFL Extra", "إكسترا دوري كرة القدم الأمريكية");
        PHRASES.put("Formula 1", "فورمولا 1");
        PHRASES.put("Main Race", "السباق الرئيسي");
        PHRASES.put("Highlight", "ملخص");
        PHRASES.put("Interview", "مقابلة");
        PHRASES.put("Countdown", "العد التنازلي");
        PHRASES.put("Pre-match", "قبل المباراة");
        PHRASES.put("Multiplex", "مباريات متزامنة");
        PHRASES.put("Salon VIP", "صالون كبار الشخصيات");
        PHRASES.put("DFB Pokal", "كأس ألمانيا");
        PHRASES.put("Fast Zone", "فاست زون");
        PHRASES.put("Formula 2", "فورمولا 2");
        PHRASES.put("Formula 4", "فورمولا 4");
        PHRASES.put("Full Time", "وقت كامل");
        PHRASES.put("Alhaseela", "الحصيلة");
        PHRASES.put("ALQALAYEL", "القلائل");
        PHRASES.put("Max Power", "ماكس باور");
        PHRASES.put("Wimbledon", "ويمبلدون");
        PHRASES.put("September", "سبتمبر");
        PHRASES.put("Magazine", "مجلة");
        PHRASES.put("Football", "كرة القدم");
        PHRASES.put("Japan GP", "جائزة اليابان الكبرى");
        PHRASES.put("Qatar GP", "جائزة قطر الكبرى");
        PHRASES.put("jump off", "جولة فاصلة");
        PHRASES.put("Jump off", "جولة فاصلة");
        PHRASES.put("Jump-Off", "جولة فاصلة");
        PHRASES.put("Jump Off", "جولة فاصلة");
        PHRASES.put("Program:", "برنامج:");
        PHRASES.put("UEL MD 6", "الجولة 6 من الدوري الأوروبي");
        PHRASES.put("Golmanía", "جولمانيا");
        PHRASES.put("GOLMANIA", "جولمانيا");
        PHRASES.put("Golmania", "جولمانيا");
        PHRASES.put("ALMAJLES", "المجلس");
        PHRASES.put("December", "ديسمبر");
        PHRASES.put("February", "فبراير");
        PHRASES.put("November", "نوفمبر");
        PHRASES.put("La Liga", "الدوري الإسباني");
        PHRASES.put("Ligue 1", "الدوري الفرنسي");
        PHRASES.put("Ligue 2", "الدرجة الثانية الفرنسية");
        PHRASES.put("Catchup", "ملخصات");
        PHRASES.put("Stories", "قصص");
        PHRASES.put("Jumping", "قفز");
        PHRASES.put("Program", "برنامج");
        PHRASES.put("Serie A", "الدوري الإيطالي");
        PHRASES.put("A Point", "نقطة");
        PHRASES.put("JARAYED", "جرايد");
        PHRASES.put("TAWASOL", "تواصل");
        PHRASES.put("Ladies’", "نهائي الفردي للسيدات");
        PHRASES.put("Week 14", "الجولة 14");
        PHRASES.put("Week 15", "الجولة 15");
        PHRASES.put("Week 16", "الجولة 16");
        PHRASES.put("Week 17", "الجولة 17");
        PHRASES.put("January", "يناير");
        PHRASES.put("October", "أكتوبر");
        PHRASES.put("LaLiga", "الدوري الإسباني");
        PHRASES.put("Moto 3", "موتو 3");
        PHRASES.put("Finals", "النهائيات");
        PHRASES.put("Review", "مراجعة");
        PHRASES.put("Week 4", "الجولة 4");
        PHRASES.put("Season", "الموسم");
        PHRASES.put("Tennis", "تنس");
        PHRASES.put("FA Cup", "كأس الاتحاد الإنجليزي");
        PHRASES.put("MotoGP", "موتو جي بي");
        PHRASES.put("Moto 2", "موتو 2");
        PHRASES.put("Race 1", "السباق 1");
        PHRASES.put("Race 2", "السباق 2");
        PHRASES.put("Race 3", "السباق 3");
        PHRASES.put("Race 4", "السباق 4");
        PHRASES.put("EN EPL", "الدوري الإنجليزي");
        PHRASES.put("Studio", "الاستوديو");
        PHRASES.put("Roland", "رولان غاروس");
        PHRASES.put("Week 1", "الجولة 1");
        PHRASES.put("Week 2", "الجولة 2");
        PHRASES.put("Week 3", "الجولة 3");
        PHRASES.put("August", "أغسطس");
        PHRASES.put("Sports", "رياضة");
        PHRASES.put("Final", "النهائي");
        PHRASES.put("Padel", "باديل");
        PHRASES.put("CSI5*", "بطولة الخمس نجوم");
        PHRASES.put("csi5*", "بطولة الخمس نجوم");
        PHRASES.put("Hasad", "حصاد");
        PHRASES.put("Golas", "جولاز");
        PHRASES.put("March", "مارس");
        PHRASES.put("April", "أبريل");
        PHRASES.put("Draw", "قرعة");
        PHRASES.put("Show", "برنامج");
        PHRASES.put("Prix", "جائزة");
        PHRASES.put("T100", "تي 100");
        PHRASES.put("FIBA", "فيبا");
        PHRASES.put("NEWS", "أخبار");
        PHRASES.put("June", "يونيو");
        PHRASES.put("July", "يوليو");
        PHRASES.put("NBA", "دوري كرة السلة الأمريكي");
        PHRASES.put("NFL", "دوري كرة القدم الأمريكية");
        PHRASES.put("GCL", "GCL");
        PHRASES.put("EFL", "الدوري الإنجليزي");
        PHRASES.put("DTM", "دي تي إم");
        PHRASES.put("EPL", "الدوري الإنجليزي");
        PHRASES.put("May", "مايو");
    }

    static {
        List<Map.Entry<String, String>> te = new ArrayList<>(TEAMS.entrySet());
        Collections.sort(te, (a, b) -> b.getKey().length() - a.getKey().length());
        TEAM_RX = new Pattern[te.size()];
        TEAM_VAL = new String[te.size()];
        for (int i = 0; i < te.size(); i++) {
            TEAM_RX[i] = Pattern.compile("(?i)(?<![A-Za-z])" + Pattern.quote(te.get(i).getKey()) + "(?![A-Za-z])");
            TEAM_VAL[i] = te.get(i).getValue();
        }
        List<Map.Entry<String, String>> pe = new ArrayList<>(PHRASES.entrySet());
        Collections.sort(pe, (a, b) -> b.getKey().length() - a.getKey().length());
        PHRASE_RX = new Pattern[pe.size()];
        PHRASE_VAL = new String[pe.size()];
        for (int i = 0; i < pe.size(); i++) {
            PHRASE_RX[i] = Pattern.compile("(?i)(?<![A-Za-z])" + Pattern.quote(pe.get(i).getKey()) + "(?![A-Za-z])");
            PHRASE_VAL[i] = pe.get(i).getValue();
        }
        RULE_RX = new Pattern[REGEX.length];
        RULE_REP = new String[REGEX.length];
        for (int i = 0; i < REGEX.length; i++) {
            RULE_RX[i] = Pattern.compile(REGEX[i][0]);
            RULE_REP[i] = REGEX[i][1];
        }
        TRANS_RX = new Pattern[TRANS.length];
        TRANS_VAL = new String[TRANS.length];
        for (int i = 0; i < TRANS.length; i++) {
            TRANS_RX[i] = Pattern.compile(Pattern.quote(TRANS[i][0]));
            TRANS_VAL[i] = TRANS[i][1];
        }
    }

    private EpgAr() {}

    static boolean hasArabic(String s) {
        return s != null && ARABIC.matcher(s).find();
    }

    /** 1.47: true when the text still has any Latin letter (so the Arabic guide must translate it). */
    static boolean hasLatin(String s) {
        return s != null && LATIN.matcher(s).find();
    }

    private static String fixMojibake(String t) {
        if (t.indexOf('\u00d8') >= 0 || t.indexOf('\u00d9') >= 0) {
            try {
                String t2 = new String(t.getBytes("ISO-8859-1"), "UTF-8");
                if (ARABIC.matcher(t2).find()) return t2;
            } catch (Exception ignored) { }
        }
        return t;
    }

    private static String fixCategory(String t) {
        return t == null ? "" : t.replace("\u0627\u0644\u0631\u064a\u0627\u0636\u0629 \u0627\u0644\u0639\u0627\u0645", "\u0627\u0644\u0631\u064a\u0627\u0636\u0629 \u0627\u0644\u0639\u0627\u0645\u0629");
    }

    private static String translit(String word) {
        String low = word.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < low.length()) {
            boolean done = false;
            for (int k = 0; k < TRANS_RX.length; k++) {
                Matcher mm = TRANS_RX[k].matcher(low);
                mm.region(i, low.length());
                if (mm.lookingAt()) {
                    out.append(TRANS_VAL[k]);
                    i = mm.end();
                    done = true;
                    break;
                }
            }
            if (!done) { out.append(low.charAt(i)); i++; }
        }
        return out.toString();
    }

    /** Arabic text for an English title; already-Arabic text is returned as is. */
    static String translate(String title) {
        if (title == null) return "";
        String t = fixMojibake(title.trim().replace('\u2019', '\'').replace('\u2018', '\'').replace('\u2013', '-'));
        if (t.isEmpty() || !LATIN.matcher(t).find()) return fixCategory(t);
        Matcher cm = CODE.matcher(t);
        StringBuffer csb = new StringBuffer();
        while (cm.find()) {
            String code = cm.group(1).toUpperCase(Locale.ROOT);
            String ar = CODES.get(code);
            cm.appendReplacement(csb, Matcher.quoteReplacement(ar != null ? "(" + ar + ")" : cm.group(0)));
        }
        cm.appendTail(csb);
        t = csb.toString();
        for (int i = 0; i < PHRASE_RX.length; i++) {
            t = PHRASE_RX[i].matcher(t).replaceAll(Matcher.quoteReplacement(PHRASE_VAL[i]));
        }
        for (int i = 0; i < TEAM_RX.length; i++) {
            t = TEAM_RX[i].matcher(t).replaceAll(Matcher.quoteReplacement(TEAM_VAL[i]));
        }
        for (int i = 0; i < RULE_RX.length; i++) {
            try { t = RULE_RX[i].matcher(t).replaceAll(RULE_REP[i]); } catch (Exception ignored) { }
        }
        t = t.replace("(Ar)", " ");
        Matcher wm = LATIN_WORD.matcher(t);
        StringBuffer sb = new StringBuffer();
        while (wm.find()) {
            String w = wm.group(0);
            w = w.replaceAll("^['.-]+|['.-]+$", "");
            wm.appendReplacement(sb, Matcher.quoteReplacement(translit(w)));
        }
        wm.appendTail(sb);
        t = sb.toString().replace("\u2122", "").replace("()", "");
        t = t.replaceAll("\\s*-\\s*", " - ").replaceAll("\\s+", " ").trim();
        while (t.startsWith("-") || t.startsWith("|") || t.startsWith("/") || t.startsWith(" ")) t = t.substring(1);
        while (t.endsWith("-") || t.endsWith("|") || t.endsWith("/") || t.endsWith(" ")) t = t.substring(0, t.length() - 1);
        return fixCategory(t.replaceAll("\\s+", " ").trim());
    }
}
