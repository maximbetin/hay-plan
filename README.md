# HayPlan

A small native Android app for planning a beach visit or a walk around town.

## Download

**[Download the latest APK](https://github.com/maximbetin/hay-plan/releases/latest/download/hayplan.apk)**
In GitHub Mobile, open this repository → Releases → Latest → **hayplan.apk**.
Open the downloaded file and allow installation from that app when Android asks.

Requires Android 8.0 or newer. The first HayPlan install is separate from earlier app versions; subsequent HayPlan releases update it normally.
For new-build notifications in GitHub Mobile, watch this repository with **Releases** enabled.
Older builds signed with another key require uninstalling first, which removes local app data.

## Use

1. Select **Beach** or **Walk** (*Playita* or *Paseíto*). Use the place picker to compare Asturias, Gran Canaria or Spain, or keep one location above the comparison.
2. **Week** shows the best available days for both activities. Choose any date to compare places on that day. Scroll the date strip for later outlooks. Each list initially shows the ten best destinations.
3. Open a weekly cell or day card for hourly conditions. Change day, activity or place in the detail. Back returns to the comparison. Tap an hour for the weather and scoring breakdown.
4. **Refresh** bypasses the one-hour cache. If updating fails, saved forecasts are clearly labelled and usable for at most 12 hours.
5. **Settings** offers English, Spanish or the system language. The theme follows the device.
6. Optional daily alerts cover Gijón and Oviedo by default. Choose a place or open its detail to set it as the sole alert destination in Settings. Delivery follows Asturias time. Tap the alert to open the recommended plan.

Dates three through six use rating bands on cards and charts, with exact heuristic scores available only inside calculation details. Dates seven days away and later are lower-confidence outlooks that also hide exact scores and best-window timing.

**Gran Canaria and Tenerife** use Canary Islands time. On phones set to Atlantic/Canary it is the default area until you pick another one.
Walk includes Tejeda, Artenara, Teror, Firgas, Fataga, Santa Lucía de Tirajana, Agüimes, Valsequillo,
Santa Brígida, Vega de San Mateo and the ten coastal locations below.

| Walk | Beach |
| --- | --- |
| Las Palmas de Gran Canaria | Las Canteras |
| Arucas | El Puertillo |
| Gáldar | Sardina del Norte |
| Agaete | Las Nieves |
| La Aldea de San Nicolás | La Aldea |
| Puerto de Mogán | Playa de Mogán |
| Arguineguín | Las Marañuelas |
| Arinaga | Playa de Arinaga |
| Ingenio | El Burrero |
| Telde | Melenara |

Coordinates from [GeoNames](https://www.geonames.org/) (CC BY 4.0), [AEMET beach forecasts](https://www.aemet.es/es/eltiempo/prediccion/playas) and the existing Las Canteras reference.
[Open-Meteo marine forecasts](https://open-meteo.com/en/docs/marine-weather-api) represent nearby sea conditions. Local shelter, breaking waves and currents may differ. Check the flags and local advice before swimming.

**Asturias** includes Gijón, Oviedo, Avilés, Luanco, Llanes, Ribadesella, Candás, Luarca,
Cangas de Onís, Salinas, Cudillero, Tapia de Casariego, Villaviciosa, Somiedo, and Redes.

Beach uses weather and available sea data from one named coastal reference:
San Lorenzo (Gijón), Salinas in Castrillón (Avilés and Salinas), Luanco, El Sablón (Llanes),
Santa Marina (Ribadesella), La Palmera (Candás), Primera y Segunda de Luarca,
[Concha de Artedo](https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-la-concha-de-artedo) (Cudillero),
[Anguileiro](https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-anguileiro) (Tapia de Casariego),
and [Rodiles](https://www.turismoasturias.es/es/descubre/costa/playas/playa-de-rodiles) (Villaviciosa).
Oviedo, Cangas de Onís, Somiedo, and Redes use labelled weather-only estimates for
outdoor leisure, not pool or river forecasts. Somiedo uses **Pola de Somiedo** weather;
Redes uses **Campo de Caso**. These references are shown in the location detail; cards only
flag inland estimates and missing sea data.
Walk uses town and nearby-area weather for walks and ordinary local routes, not an exact
trail, mountain or elevation forecast. Scores include apparent temperature, rain amount and
chance, sustained wind and gusts, cloud cover, humidity, visibility, UV and severe weather.
See [Scoring rules](docs/SCORING.md) for how the ratings work.

Built with Kotlin and Jetpack Compose. No accounts or backend.
Weather: [Open-Meteo](https://open-meteo.com/) · CC BY 4.0.
Ratings estimate comfort, not safety; severe conditions remain visible even when the overall average is high. Check local warnings and conditions.
