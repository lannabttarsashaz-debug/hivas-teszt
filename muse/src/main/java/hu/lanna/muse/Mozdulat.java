package hu.lanna.muse;

/** A kis sárkány mozdulatai: meddig tartanak, milyen pózban, és csap-e közben a szárnyával. */
enum Mozdulat {
    UGRAS(1300, Sarkany.Poz.VIDAM, true),
    SZIVEK(3200, Sarkany.Poz.VIDAM, false),
    TANCLEPES(3600, Sarkany.Poz.ALAP, false),
    PORGES(1500, Sarkany.Poz.ALAP, true),
    REPULES(4300, Sarkany.Poz.ALAP, false),
    BUBOREK(4000, Sarkany.Poz.ALAP, false),
    CSILLAGOK(2400, Sarkany.Poz.VIDAM, true),
    TUSSZENTES(2500, Sarkany.Poz.ALAP, false),
    SZIVARVANY(4200, Sarkany.Poz.VIDAM, false),
    HOESES(7000, Sarkany.Poz.ALAP, false),
    PILLANGO(6500, Sarkany.Poz.ALAP, false),
    GONDOLKODAS(2600, Sarkany.Poz.ALAP, false),
    DOBAS(1300, Sarkany.Poz.ALAP, true),
    KONFETTI(2600, Sarkany.Poz.VIDAM, true),
    FEJRAZAS(1700, Sarkany.Poz.ALAP, false),
    BOLINTAS(1100, Sarkany.Poz.ALAP, false);

    final long hossz;
    final Sarkany.Poz poz;
    final boolean szarnycsapas;

    Mozdulat(long hossz, Sarkany.Poz poz, boolean szarnycsapas) {
        this.hossz = hossz;
        this.poz = poz;
        this.szarnycsapas = szarnycsapas;
    }
}
