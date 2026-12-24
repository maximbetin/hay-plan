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

1. The home screen answers three questions. **Now** says whether going out is worth it and how much light is left. The day strip shows the next seven days. The list ranks where to go on the chosen day, with the best hours for each place.
2. Pick the area (Asturias, Gran Canaria or Spain) at the top and **Beach** or **Walk** (*Playita* or *Paseíto*) below it. Tap a day to compare places on that day. The list starts with the six best; **Show all** opens the rest.
3. Open a place for its own week, best hours and hourly conditions. Tap an hour, or **More data**, for the scoring breakdown. The star marks it as your place, which then leads the list and the Now card in its area.
4. Pull down to refresh and bypass the one-hour cache. If updating fails, saved forecasts are clearly labelled and usable for at most 12 hours.
5. **Settings** offers English, Spanish or the system language. The theme follows the device.
6. Optional daily alerts cover Gijón and Oviedo by default. Star a place to be able to choose it as the sole alert destination in Settings. Delivery follows Asturias time. Tap the alert to open the recommended plan.

Places show a rating word and the warmest it feels; exact heuristic scores appear only in the explanations. Days three through six are marked as likely to change, and later days are not shown.

**Gran Canaria and Tenerife** use Canary Islands time. On phones set to Atlantic/Canary it is the default area until you pick another one.
Walk includes Tejeda, Artenara, Teror, Firgas, Fataga, Santa Lucía de Tirajana, Agüimes, Valsequillo,
Santa Brígida, Vega de San Mateo and the twelve coastal locations below.

| Walk | Beach |
| --- | --- |
| Las Palmas de Gran Canaria | Las Canteras |
| Arucas | El Puertillo |
| Gáldar | Sardina del Norte |
| Agaete | Las Nieves |
| La Aldea de San Nicolás | La Aldea |
| Puerto de Mogán | Playa de Mogán |
| Arguineguín | Las Marañuelas |
| Maspalomas | Playa de Maspalomas |
| Playa del Inglés | Playa del Inglés |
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
