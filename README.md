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

1. Choose **Beach** or **Walk** (in Spanish, *Playita* and *Paseíto*). Tap the place name and choose a location in Asturias, Gran Canaria or Spain. The app remembers the area and ranks its locations by their best day this week.
2. The week opens on a recommended place. Tap a cell for the day's details and use Back to return. Gran Canaria also has a weekly comparison grid for the island, with the top ten places shown first.
3. Beach shows the named beach, estimated sea surface temperature and waves. Walk shows cloud cover and visibility. The best three hours are highlighted separately from the daylight summary.
4. Tap a location for its 7-day chart, hourly results with the best three hours highlighted, and score explanations. Tap the place name to switch to another location without going back. Date and activity changes keep that location open.
5. Use **Refresh** to bypass the one-hour forecast cache. If updating fails, saved data is used for at most 12 hours and clearly labelled.
6. The app follows English or Spanish system language by default. Open **Settings** to override it; the choice is saved on the phone. Light and dark system themes are supported.
7. Optionally enable the **Daily plan notification** in Settings and choose a time. Around that time in Asturias, a compact notification recommends Beach or walking for Gijón and walking for Oviedo; tap it to open today’s overview.

Dates three through six use rating bands on cards and charts, with exact heuristic scores available only inside calculation details. Dates seven days away and later are lower-confidence outlooks that also hide exact scores and best-window timing.

**Gran Canaria** uses Canary Islands time. On phones set to Atlantic/Canary it is the default area until you pick another one.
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
