package com.werkhaus.velvet.common.demo;

/**
 * The 30 demo guests, shared by guest-service (profiles) and reservation-service (bookings).
 * Guest N (1-based) has ID {@link DemoIds#guest(int)}.
 */
public final class DemoGuests {

    /** name, phone (E.164), email, category (V=VIP / R=Regular / N=New), visits, no-shows, labels (comma) */
    public static final String[][] ALL = {
            {"Laila Mansour", "+201001112233", "laila.mansour@example.com", "V", "14", "0", "Window seat,Anniversary"},
            {"Omar Khaled", "+201002223344", "omar.k@example.com", "V", "22", "0", "Regular at bar"},
            {"Hana Youssef", "+201003334455", null, "R", "6", "0", "Nut allergy"},
            {"Mostafa Ibrahim", "+201004445566", "mostafa.i@example.com", "R", "4", "1", ""},
            {"Yasmin Fawzy", "+201005556677", "yasmin.f@example.com", "V", "9", "0", "Birthday"},
            {"Karim Nabil", "+201006667788", null, "R", "3", "0", "Vegetarian"},
            {"Salma Ashraf", "+201007778899", "salma.a@example.com", "N", "0", "0", ""},
            {"Ahmed Samy", "+201008889900", null, "R", "5", "2", ""},
            {"Nadine Hosny", "+201009990011", "nadine.h@example.com", "V", "11", "0", "Window seat"},
            {"Tarek Fahmy", "+201110001122", null, "R", "2", "0", ""},
            {"Dina Saleh", "+201111112233", "dina.s@example.com", "R", "7", "0", "Birthday,Vegetarian"},
            {"Ziad Mounir", "+201112223344", null, "N", "1", "0", ""},
            {"Rana Abdelaziz", "+201113334455", "rana.a@example.com", "V", "16", "0", "Anniversary"},
            {"Youssef Hamdy", "+201114445566", null, "R", "3", "1", ""},
            {"Mariam Lotfy", "+201115556677", "mariam.l@example.com", "R", "4", "0", "Nut allergy"},
            {"Seif Adel", "+201116667788", null, "N", "0", "0", ""},
            {"Habiba Sherif", "+201117778899", "habiba.s@example.com", "R", "5", "0", "Window seat"},
            {"Mahmoud Reda", "+201118889900", null, "R", "2", "0", ""},
            {"Farida Gamal", "+201200001122", "farida.g@example.com", "V", "8", "0", "Birthday"},
            {"Hazem Salah", "+201201112233", null, "R", "1", "3", ""},
            {"Nour El Din", "+201202223344", "nour.eldin@example.com", "R", "6", "0", "Regular at bar"},
            {"Jana Wael", "+201203334455", null, "N", "0", "0", "Vegetarian"},
            {"Adham Fouad", "+201204445566", "adham.f@example.com", "R", "3", "0", ""},
            {"Malak Hesham", "+201205556677", null, "R", "2", "1", ""},
            {"Khaled Morsy", "+201206667788", "khaled.m@example.com", "V", "19", "0", "Window seat,Regular at bar"},
            {"Lina Badawy", "+201207778899", null, "N", "0", "0", ""},
            {"Hassan Ezzat", "+201550001122", "hassan.e@example.com", "R", "4", "0", "Anniversary"},
            {"Aya Mamdouh", "+201551112233", null, "R", "1", "0", "Nut allergy"},
            {"Sherif Kamel", "+201552223344", "sherif.k@example.com", "N", "0", "0", ""},
            {"Rania Soliman", "+201553334455", "rania.s@example.com", "V", "12", "0", "Birthday,Window seat"},
    };

    private DemoGuests() {
    }

    public static String name(int number) {
        return ALL[number - 1][0];
    }

    public static String phone(int number) {
        return ALL[number - 1][1];
    }

    public static String email(int number) {
        return ALL[number - 1][2];
    }

    public static boolean vip(int number) {
        return "V".equals(ALL[number - 1][3]);
    }
}
