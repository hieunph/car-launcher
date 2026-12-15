Test-only API response excerpts captured 11/12/2026.
photon-saigon.json: Photon https://photon.komoot.io/api/ search near Ho Chi Minh City.
osrm-saigon.json: FOSSGIS OSRM car route between public coordinates
106.7009,10.7769 and 106.6958,10.7722, full GeoJSON with turn steps.
Data: © OpenStreetMap contributors, ODbL. https://www.openstreetmap.org/copyright
Small test fixtures, no actual vehicle location or user account data.
These files are included only in the instrumentation APK, not MG-Home.apk.

poi-hcm.json: captured13/12/2026 from VK Maps Overpass
https://maps.vk.com/osm/tools/overpass/api/interpreter
Query: amenity fuel/parking within2km of public coordinates10.7769,106.7009;
node/way/relation centers, bounded301 elements and count.
© OpenStreetMap contributors, ODbL. https://www.openstreetmap.org/copyright
This fixture is test-only and does not contain a vehicle GPS trace.
osrm-cost-direct.json / osrm-cost-via.json: captured14/12/2026 by Android HTTPS
from FOSSGIS OSRM at public Ho Chi Minh City coordinates. Lightweight route
metrics with and without an intermediate route point; no vehicle GPS trace.
Same OSM/ODbL attribution above. These files stay only in the instrumentation APK.
