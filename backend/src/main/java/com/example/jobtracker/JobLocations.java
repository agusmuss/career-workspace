package com.example.jobtracker;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class JobLocations {
    private static final Set<String> EUROPE_CODES = Set.of(
            "AL", "AD", "AT", "BY", "BE", "BA", "BG", "HR", "CY", "CZ", "DK",
            "EE", "FI", "FR", "DE", "GR", "HU", "IS", "IE", "IT", "LV", "LI",
            "LT", "LU", "MT", "MD", "MC", "ME", "NL", "MK", "NO", "PL", "PT",
            "RO", "RU", "SM", "RS", "SK", "SI", "ES", "SE", "CH", "TR", "UA", "GB", "VA",
            "AX", "FO", "GG", "GI", "IM", "JE", "SJ"
    );
    private static final Set<String> COUNTRY_CODES =
            Set.copyOf(Arrays.asList(Locale.getISOCountries()));
    private static final Map<String, Set<String>> REGION_CODES = Map.of(
            "EUROPE", EUROPE_CODES,
            "ASIA", codes("AF AM AZ BH BD BT BN KH CN GE HK IN ID IR IQ IL JP JO KZ KP KR KW KG LA LB MO MY MV MN MM NP OM PK PS PH QA SA SG LK SY TW TJ TH TL TR TM AE UZ VN YE RU CY"),
            "AFRICA", codes("DZ AO BJ BW BF BI CV CM CF TD KM CG CD CI DJ EG GQ ER SZ ET GA GM GH GN GW IO KE LS LR LY MG MW ML MR MU YT MA MZ NA NE NG RE RW SH ST SN SC SL SO ZA SS SD TZ TG TN UG EH ZM ZW"),
            "NORTH_AMERICA", codes("AG AI AW BS BB BZ BM BQ CA KY CR CU CW DM DO SV GL GD GP GT HT HN JM MQ MX MS NI PA PR BL KN LC MF PM VC SX TT TC US VG VI"),
            "SOUTH_AMERICA", codes("AR BO BR CL CO EC FK GF GY PY PE SR UY VE"),
            "OCEANIA", codes("AS AU CX CC CK FJ PF GU KI MH FM NR NC NZ NU NF MP PW PG PN WS SB TK TO TV UM VU WF"),
            "ANTARCTICA", codes("AQ BV TF HM GS"));
    private static final Map<String, Set<String>> NAMED_AREAS = Map.ofEntries(
            Map.entry("europe", EUROPE_CODES), Map.entry("european union", codes("AT BE BG HR CY CZ DK EE FI FR DE GR HU IE IT LV LT LU MT NL PL PT RO SK SI ES SE")),
            Map.entry("eu", codes("AT BE BG HR CY CZ DK EE FI FR DE GR HU IE IT LV LT LU MT NL PL PT RO SK SI ES SE")),
            Map.entry("asia", REGION_CODES.get("ASIA")), Map.entry("africa", REGION_CODES.get("AFRICA")),
            Map.entry("north america", REGION_CODES.get("NORTH_AMERICA")), Map.entry("south america", REGION_CODES.get("SOUTH_AMERICA")),
            Map.entry("oceania", REGION_CODES.get("OCEANIA")), Map.entry("antarctica", REGION_CODES.get("ANTARCTICA")),
            Map.entry("americas", union(REGION_CODES.get("NORTH_AMERICA"), REGION_CODES.get("SOUTH_AMERICA"))),
            Map.entry("latin america", codes("AR BO BR CL CO EC GY PY PE SR UY VE BZ CR CU DO SV GT HT HN MX NI PA PR")),
            Map.entry("latam", codes("AR BO BR CL CO EC GY PY PE SR UY VE BZ CR CU DO SV GT HT HN MX NI PA PR")),
            Map.entry("apac", union(REGION_CODES.get("ASIA"), REGION_CODES.get("OCEANIA"))),
            Map.entry("asia pacific", union(REGION_CODES.get("ASIA"), REGION_CODES.get("OCEANIA"))),
            Map.entry("emea", union(union(EUROPE_CODES, REGION_CODES.get("AFRICA")), codes("BH IR IQ IL JO KW LB OM PS QA SA SY AE YE"))));
    private static final Set<String> WORLDWIDE = Set.of("worldwide", "anywhere", "global");
    private static final Map<String, Set<String>> ALIASES = Map.ofEntries(
            Map.entry("US", Set.of("united states", "united states of america", "usa", "u.s.a.")),
            Map.entry("GB", Set.of("united kingdom", "uk", "great britain")),
            Map.entry("CZ", Set.of("czechia", "czech republic")),
            Map.entry("TR", Set.of("türkiye", "turkey")),
            Map.entry("RU", Set.of("russia", "russian federation")),
            Map.entry("MD", Set.of("moldova", "republic of moldova")),
            Map.entry("VA", Set.of("vatican city", "holy see")),
            Map.entry("MK", Set.of("north macedonia", "macedonia")),
            Map.entry("DE", Set.of("germany", "deutschland", "allemagne")),
            Map.entry("NL", Set.of("netherlands", "nederland", "the netherlands", "niederlande")),
            Map.entry("AT", Set.of("austria", "österreich")),
            Map.entry("CH", Set.of("switzerland", "schweiz", "suisse")),
            Map.entry("KR", Set.of("south korea", "republic of korea")),
            Map.entry("TW", Set.of("taiwan", "taiwan, province of china")),
            Map.entry("VN", Set.of("vietnam", "viet nam")));
    private static final Map<String, String> KNOWN_CITIES = Map.ofEntries(
            Map.entry("berlin", "DE"), Map.entry("hamburg", "DE"), Map.entry("munich", "DE"), Map.entry("münchen", "DE"),
            Map.entry("frankfurt", "DE"), Map.entry("frankfurt am main", "DE"), Map.entry("cologne", "DE"), Map.entry("köln", "DE"),
            Map.entry("stuttgart", "DE"), Map.entry("düsseldorf", "DE"), Map.entry("leipzig", "DE"), Map.entry("dresden", "DE"),
            Map.entry("amsterdam", "NL"), Map.entry("rotterdam", "NL"), Map.entry("paris", "FR"), Map.entry("lyon", "FR"),
            Map.entry("london", "GB"), Map.entry("manchester", "GB"), Map.entry("vienna", "AT"), Map.entry("wien", "AT"),
            Map.entry("zurich", "CH"), Map.entry("zürich", "CH"), Map.entry("budapest", "HU"));
    private static final List<CountryOption> COUNTRIES = COUNTRY_CODES.stream()
            .map(code -> new CountryOption(
                    code, Locale.of("", code).getDisplayCountry(Locale.ENGLISH),
                    EUROPE_CODES.contains(code), REGION_CODES.keySet().stream().filter(region -> inRegion(code, region)).sorted().toList()))
            .sorted(Comparator.comparing(CountryOption::name))
            .toList();

    private JobLocations() {}

    public record CountryOption(String code, String name, boolean european, List<String> regions) {}

    public static Set<String> regions() {
        return union(REGION_CODES.keySet(), Set.of("ANYWHERE"));
    }

    public static boolean inRegion(String country, String region) {
        return region.equals("ANYWHERE") || REGION_CODES.getOrDefault(region, Set.of()).contains(country);
    }

    public static List<CountryOption> countries() {
        return COUNTRIES;
    }

    public static boolean supported(String code) {
        return COUNTRY_CODES.contains(code);
    }

    public static boolean european(String code) {
        return EUROPE_CODES.contains(code);
    }

    public static boolean matches(List<String> restrictions, String region, String country) {
        Set<String> names = restrictions.stream()
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        if (names.isEmpty() || names.stream().anyMatch(WORLDWIDE::contains)) return true;

        if (!country.isEmpty()) {
            String countryName = Locale.of("", country).getDisplayCountry(Locale.ENGLISH)
                    .toLowerCase(Locale.ROOT);
            return names.contains(countryName)
                    || names.stream().anyMatch(ALIASES.getOrDefault(country, Set.of())::contains)
                    || names.contains(country.toLowerCase(Locale.ROOT))
                    || names.stream().anyMatch(name -> NAMED_AREAS.getOrDefault(name, Set.of()).contains(country));
        }

        return region.equals("ANYWHERE")
                || (region.equals("EUROPE") && names.contains("kosovo"))
                || REGION_CODES.getOrDefault(region, Set.of()).stream().anyMatch(code -> {
                    String name = Locale.of("", code).getDisplayCountry(Locale.ENGLISH).toLowerCase(Locale.ROOT);
                    return names.contains(name) || names.contains(code.toLowerCase(Locale.ROOT))
                            || names.stream().anyMatch(ALIASES.getOrDefault(code, Set.of())::contains)
                            || names.stream().anyMatch(area -> NAMED_AREAS.getOrDefault(area, Set.of()).contains(code));
                });
    }

    /** Resolve explicit country names/codes, then a small list of common city labels.
     * Unknown office locations are never interpreted as worldwide. */
    public static List<String> countriesForOffice(String location) {
        String text = location == null ? "" : location.trim().toLowerCase(Locale.ROOT);
        String last = text.substring(text.lastIndexOf(',') + 1).trim();
        List<String> result = COUNTRY_CODES.stream().filter(code -> {
            String name = Locale.of("", code).getDisplayCountry(Locale.ENGLISH).toLowerCase(Locale.ROOT);
            return last.equals(name) || last.equals(code.toLowerCase(Locale.ROOT))
                    || ALIASES.getOrDefault(code, Set.of()).contains(last);
        }).map(code -> Locale.of("", code).getDisplayCountry(Locale.ENGLISH)).sorted().toList();
        if (!result.isEmpty()) return result;
        String city = text.split(",", 2)[0].trim();
        String code = KNOWN_CITIES.get(city);
        return code == null ? List.of() : List.of(Locale.of("", code).getDisplayCountry(Locale.ENGLISH));
    }

    public static boolean matchesOffice(String location, String region, String country) {
        if (region.equals("ANYWHERE") && country.isBlank()) return true;
        List<String> countries = countriesForOffice(location);
        return !countries.isEmpty() && matches(countries, region, country);
    }

    private static Set<String> codes(String text) { return Set.of(text.split(" ")); }

    private static Set<String> union(Set<String> left, Set<String> right) {
        Set<String> result = new HashSet<>(left);
        result.addAll(right);
        return Set.copyOf(result);
    }

}
