package com.mbk.hayplan.data

import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.HourlyConditions
import java.time.Instant
import java.time.ZoneId

data class Coordinates(val latitude: Double, val longitude: Double)
data class CoastalReference(val name: String, val coordinates: Coordinates)

/** Each comparison uses one local calendar, even when the phone is in another time zone. */
enum class PlaceArea(val zone: ZoneId) {
    ASTURIAS(ZoneId.of("Europe/Madrid")),
    GRAN_CANARIA(ZoneId.of("Atlantic/Canary")),
    SPAIN(ZoneId.of("Europe/Madrid")),
}

data class HayPlanLocation(
    val id: String,
    val name: String,
    val region: String,
    val coordinates: Coordinates,
    val coast: CoastalReference? = null,
    val weatherReference: String? = null,
    val area: PlaceArea = PlaceArea.ASTURIAS,
) {
    val zone: ZoneId get() = if (id == "tenerife") PlaceArea.GRAN_CANARIA.zone else area.zone
}

object LocationCatalog {
    val zone: ZoneId = PlaceArea.ASTURIAS.zone
    val locations = listOf(
        HayPlanLocation(
            id = "gijon",
            name = "Gijón",
            region = "Asturias",
            coordinates = Coordinates(43.5322015, -5.6611195),
            // One representative coastal point, not a catalog or a beach-specific safety forecast.
            // https://opendata.gijon.es/descargar.php?id=749&tipo=XHTML
            coast = CoastalReference("San Lorenzo", Coordinates(43.541062, -5.650062)),
        ),
        HayPlanLocation(
            id = "oviedo",
            name = "Oviedo",
            region = "Asturias",
            coordinates = Coordinates(43.36029, -5.84476),
        ),
        HayPlanLocation(
            id = "aviles",
            name = "Avilés",
            region = "Asturias",
            // GeoNames populated-place centre: https://www.geonames.org/advanced-search.html?country=ES&q=Asturias
            coordinates = Coordinates(43.554728, -5.924832),
            // Nearby reference in Castrillón; not represented as being inside Avilés municipality.
            // Instituto Geográfico Nacional entry: https://nomenclator.asturias.me/castrillon/i/84850591/playa-de-salinas
            coast = CoastalReference("Salinas (Castrillón)", Coordinates(43.578125397, -5.96411084)),
        ),
        HayPlanLocation(
            // New town centres: Open-Meteo geocoding (GeoNames), verified September 2026.
            id = "luanco", name = "Luanco", region = "Asturias",
            coordinates = Coordinates(43.61517, -5.79344),
            // Turismo Asturias GPS; the marine client selects the nearest sea grid cell.
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-luanco
            coast = CoastalReference("Luanco", Coordinates(43.618597, -5.787932)),
        ),
        HayPlanLocation(
            id = "llanes", name = "Llanes", region = "Asturias",
            coordinates = Coordinates(43.41982, -4.75485),
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-el-sablon
            coast = CoastalReference("El Sablón", Coordinates(43.42294, -4.75275)),
        ),
        HayPlanLocation(
            id = "ribadesella", name = "Ribadesella", region = "Asturias",
            coordinates = Coordinates(43.46145, -5.05955),
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-ribadesella-santa-marina
            coast = CoastalReference("Santa Marina", Coordinates(43.465361, -5.070060)),
        ),
        HayPlanLocation(
            id = "candas", name = "Candás", region = "Asturias",
            coordinates = Coordinates(43.58922, -5.76735),
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-la-palmera
            coast = CoastalReference("La Palmera", Coordinates(43.587525, -5.761127)),
        ),
        HayPlanLocation(
            id = "luarca", name = "Luarca", region = "Asturias",
            coordinates = Coordinates(43.54343, -6.53986),
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-1-y-2-de-luarca
            coast = CoastalReference("Primera y Segunda de Luarca", Coordinates(43.546709, -6.538224)),
        ),
        HayPlanLocation(
            id = "cangas-de-onis", name = "Cangas de Onís", region = "Asturias",
            coordinates = Coordinates(43.3514, -5.12916),
            // Inland: weather only, as for Oviedo; no river or lake conditions inferred.
        ),
        HayPlanLocation(
            id = "salinas", name = "Salinas", region = "Asturias",
            coordinates = Coordinates(43.57669, -5.95575),
            // Same beach point as Avilés so the marine request/cache is shared.
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-salinas
            coast = CoastalReference("Salinas (Castrillón)", Coordinates(43.578125397, -5.96411084)),
        ),
        HayPlanLocation(
            id = "cudillero", name = "Cudillero", region = "Asturias",
            coordinates = Coordinates(43.56217, -6.14589),
            // Representative beach in the municipality, not in the harbour itself.
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-la-concha-de-artedo
            coast = CoastalReference("Concha de Artedo", Coordinates(43.56453, -6.18882)),
        ),
        HayPlanLocation(
            id = "tapia-de-casariego", name = "Tapia de Casariego", region = "Asturias",
            coordinates = Coordinates(43.57019, -6.94383),
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-anguileiro
            coast = CoastalReference("Anguileiro", Coordinates(43.566243, -6.949220)),
        ),
        HayPlanLocation(
            id = "villaviciosa", name = "Villaviciosa", region = "Asturias",
            coordinates = Coordinates(43.48126, -5.43574),
            // Beach at the estuary mouth; weather remains the town's weather.
            // https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-rodiles
            coast = CoastalReference("Rodiles", Coordinates(43.533404, -5.379658)),
        ),
        HayPlanLocation(
            id = "somiedo", name = "Somiedo", region = "Asturias",
            coordinates = Coordinates(43.0929, -6.25629),
            // Park visitor centre is in Pola de Somiedo; no whole-park/mountain forecast.
            // https://www.turismoasturias.es/es/descubre/donde-ir/municipios/somiedo
            weatherReference = "Pola de Somiedo",
        ),
        HayPlanLocation(
            id = "redes", name = "Redes", region = "Asturias",
            coordinates = Coordinates(43.1831, -5.34476),
            // Campo de Caso is the visitor-centre town for Redes, not a coastal location.
            // https://www.turismoasturias.es/es/-/blogs/las-10-mejores-cosas-que-ver-y-hacer-en-el-parque-natural-de-redes
            weatherReference = "Campo de Caso",
        ),
        // Rest of Spain. Town centres are the Open-Meteo geocoding (GeoNames) points; each beach point
        // lies inside the city's main urban beach as mapped in OpenStreetMap, and the marine client
        // selects the nearest sea grid cell. Inland cities have no
        // coast, so they are offered for Walk only.
        HayPlanLocation(
            id = "madrid", name = "Madrid", region = "Comunidad de Madrid",
            coordinates = Coordinates(40.4165, -3.70256), area = PlaceArea.SPAIN,
        ),
        HayPlanLocation(
            id = "barcelona", name = "Barcelona", region = "Cataluña",
            coordinates = Coordinates(41.38879, 2.15899), area = PlaceArea.SPAIN,
            coast = CoastalReference("Barceloneta", Coordinates(41.3784, 2.1925)),
        ),
        HayPlanLocation(
            id = "valencia", name = "Valencia", region = "Comunidad Valenciana",
            coordinates = Coordinates(39.47391, -0.37966), area = PlaceArea.SPAIN,
            coast = CoastalReference("Malvarrosa", Coordinates(39.4777, -0.3235)),
        ),
        HayPlanLocation(
            id = "alicante", name = "Alicante", region = "Comunidad Valenciana",
            coordinates = Coordinates(38.34517, -0.48149), area = PlaceArea.SPAIN,
            coast = CoastalReference("Postiguet", Coordinates(38.3462, -0.4763)),
        ),
        HayPlanLocation(
            id = "granada", name = "Granada", region = "Andalucía",
            coordinates = Coordinates(37.18817, -3.60667), area = PlaceArea.SPAIN,
        ),
        HayPlanLocation(
            id = "sevilla", name = "Sevilla", region = "Andalucía",
            coordinates = Coordinates(37.38283, -5.97317), area = PlaceArea.SPAIN,
        ),
        HayPlanLocation(
            id = "cadiz", name = "Cádiz", region = "Andalucía",
            coordinates = Coordinates(36.52672, -6.2891), area = PlaceArea.SPAIN,
            coast = CoastalReference("La Victoria", Coordinates(36.5062, -6.2793)),
        ),
        HayPlanLocation(
            id = "malaga", name = "Málaga", region = "Andalucía",
            coordinates = Coordinates(36.72016, -4.42034), area = PlaceArea.SPAIN,
            coast = CoastalReference("La Malagueta", Coordinates(36.7164, -4.4109)),
        ),
        HayPlanLocation(
            id = "palma", name = "Palma de Mallorca", region = "Islas Baleares",
            coordinates = Coordinates(39.56939, 2.65024), area = PlaceArea.SPAIN,
            coast = CoastalReference("Can Pere Antoni", Coordinates(39.5625, 2.6620)),
        ),
        HayPlanLocation(
            id = "a-coruna", name = "A Coruña", region = "Galicia",
            coordinates = Coordinates(43.37135, -8.396), area = PlaceArea.SPAIN,
            coast = CoastalReference("Riazor", Coordinates(43.3691, -8.4091)),
        ),
        HayPlanLocation(
            id = "santander", name = "Santander", region = "Cantabria",
            coordinates = Coordinates(43.46589, -3.80493), area = PlaceArea.SPAIN,
            coast = CoastalReference("El Sardinero", Coordinates(43.4773, -3.7872)),
        ),
        HayPlanLocation(
            id = "bilbao", name = "Bilbao", region = "País Vasco",
            coordinates = Coordinates(43.26271, -2.92528), area = PlaceArea.SPAIN,
        ),
        HayPlanLocation(
            id = "san-sebastian", name = "San Sebastián", region = "País Vasco",
            coordinates = Coordinates(43.31283, -1.97499), area = PlaceArea.SPAIN,
            coast = CoastalReference("La Concha", Coordinates(43.3176, -1.9865)),
        ),
        HayPlanLocation(
            id = "tenerife", name = "Tenerife", region = "Canarias",
            // Santa Cruz is the reference town; the south of the island is often sunnier.
            coordinates = Coordinates(28.46824, -16.25462), area = PlaceArea.SPAIN,
            weatherReference = "Santa Cruz de Tenerife",
            coast = CoastalReference("Las Teresitas", Coordinates(28.5085, -16.1860)),
        ),
        // Gran Canaria. Town centres from GeoNames (CC BY 4.0, https://www.geonames.org/).
        // Beach references from AEMET (https://www.aemet.es/es/eltiempo/prediccion/playas)
        // except Las Canteras (existing reference), Las Marañuelas and Mogán (GeoNames).
        granCanaria("las-palmas", "Las Palmas de Gran Canaria", 28.10178, -15.41573,
            CoastalReference("Las Canteras", Coordinates(28.1396, -15.4366))),
        granCanaria("arucas", "Arucas", 28.11983, -15.52325,
            CoastalReference("El Puertillo", Coordinates(28.15000, -15.53556))),
        granCanaria("galdar", "Gáldar", 28.14701, -15.65020,
            CoastalReference("Sardina del Norte", Coordinates(28.15194, -15.69611))),
        granCanaria("agaete", "Agaete", 28.10023, -15.69998,
            CoastalReference("Las Nieves", Coordinates(28.10083, -15.71028))),
        granCanaria("la-aldea", "La Aldea de San Nicolás", 27.98910, -15.78126,
            CoastalReference("La Aldea", Coordinates(28.00639, -15.81722))),
        granCanaria("puerto-de-mogan", "Puerto de Mogán", 27.81792, -15.76540,
            CoastalReference("Playa de Mogán", Coordinates(27.81801, -15.76287))),
        granCanaria("arguineguin", "Arguineguín", 27.75647, -15.68079,
            CoastalReference("Las Marañuelas", Coordinates(27.75915, -15.68215))),
        granCanaria("maspalomas", "Maspalomas", 27.76056, -15.58602,
            CoastalReference("Playa de Maspalomas", Coordinates(27.73778, -15.58306))),
        granCanaria("playa-del-ingles", "Playa del Inglés", 27.75670, -15.57870,
            CoastalReference("Playa del Inglés", Coordinates(27.74778, -15.56167))),
        granCanaria("arinaga", "Arinaga", 27.85824, -15.39408,
            CoastalReference("Playa de Arinaga", Coordinates(27.85694, -15.39750))),
        granCanaria("ingenio", "Ingenio", 27.91855, -15.43433,
            CoastalReference("El Burrero", Coordinates(27.91111, -15.38750))),
        granCanaria("telde", "Telde", 27.99243, -15.41915,
            CoastalReference("Melenara", Coordinates(27.98750, -15.37583))),
        granCanaria("aguimes", "Agüimes", 27.90539, -15.44609),
        granCanaria("santa-lucia", "Santa Lucía de Tirajana", 27.91174, -15.54071),
        granCanaria("fataga", "Fataga", 27.88718, -15.56454),
        granCanaria("tejeda", "Tejeda", 27.99508, -15.61543),
        granCanaria("artenara", "Artenara", 28.02055, -15.64693),
        granCanaria("teror", "Teror", 28.06062, -15.54909),
        granCanaria("firgas", "Firgas", 28.10711, -15.56299),
        granCanaria("vega-de-san-mateo", "Vega de San Mateo", 28.00892, -15.53330),
        granCanaria("valsequillo", "Valsequillo", 27.98562, -15.49725),
        granCanaria("santa-brigida", "Santa Brígida", 28.03197, -15.50425),
    )

    private fun granCanaria(id: String, name: String, latitude: Double, longitude: Double,
                           coast: CoastalReference? = null) =
        HayPlanLocation(id, name, "Gran Canaria", Coordinates(latitude, longitude), coast,
            area = PlaceArea.GRAN_CANARIA)
}

data class ForecastSourceStatus(
    val label: String,
    val fetchedAt: Instant,
    val refreshFailed: Boolean,
    val persistenceFailed: Boolean,
)

enum class ForecastIssue(val message: String) {
    WEATHER_UNAVAILABLE("Weather forecast unavailable."),
    BEACH_WEATHER_FALLBACK("Beach weather unavailable · using town weather"),
    SEA_UNAVAILABLE("Sea forecast unavailable · using weather only");

    fun contains(text: String): Boolean = message.contains(text)
}

data class ActivityForecastData(
    val hours: List<HourlyConditions> = emptyList(),
    val sources: List<ForecastSourceStatus> = emptyList(),
    val errors: List<ForecastIssue> = emptyList(),
)

data class LocationForecast(
    val location: HayPlanLocation,
    val weather: ActivityForecastData,
    val beach: ActivityForecastData = weather,
) {
    fun forActivity(activity: ActivityType): ActivityForecastData = when (activity) {
        ActivityType.BEACH -> beach
        ActivityType.HIKING -> weather
    }
}
