# Changelog

## [1.0.2]

- Google Play offers Cupola only to phones that can run it: 64-bit Android on ARM. On other devices the wallpaper crashed at start.
- The station keeps its normal altitude when the phone's clock is years in the past.
- Guarded the Sun glow and the ground contrast against invalid values that some graphics drivers can return.
- About screen: a message appears when no app can open the Google Play page.
- Newer bundled ISS orbit data.

## [1.0.1]

- Earth closer to photos taken from the ISS: sharper ground detail, shallow seas keep their turquoise, clouds lit from the low Sun, city lights as single settlements, stars and the Milky Way at their real brightness, a camera-like tone curve.
- New optional Camera look (sensor grain and lens vignette) under Settings > Effects, off by default.
- Lower battery use: the High quality step renders the Earth at a lower internal resolution, and the quality step rises only while the phone is still.
- Fixed a crash when switching live wallpapers in the system picker.
- About screen: rate Cupola on Google Play.

## [1.0.0]

- First release: the Earth from inside the ISS Cupola as a live wallpaper, on a realistic orbit computed on the device from bundled orbit data that is refreshed once a day from the project's website (optional).
- Day and night, seasonal Earth colours, clouds, atmosphere, city lights, the Moon and stars.
- Look-around by tilting the phone, idle float, two rest views (diagonal, nadir).
- Battery settings: frame rate at rest, quality cap, clouds switch.
- Info screen with the ground point, its local time and the next pass over a home city; share the current view.
- No ads, no tracking. The only network use is the daily download of public ISS orbit data, which can be turned off in the settings.
