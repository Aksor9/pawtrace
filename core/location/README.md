# `:core:location`

Adapters for the phone's GPS and compass, without Google Play Services (ADR-007).

- `PhoneLocationSource` uses the fused provider of Android 12 and later, and the GPS on earlier versions. It asks for high accuracy, and saves battery with the pace of each use. The altitude is only there when the phone knows it above the sea level (Android 14 and later).
- `PhoneHeadingSource` joins the rotation vector with the declination of the World Magnetic Model that Android carries, so the headings are relative to the true north and work offline. It says when the compass needs calibration.

Both sensors are on only while someone collects their flow: the contract tests of the ports check it.
