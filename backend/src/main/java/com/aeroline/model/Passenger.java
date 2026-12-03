package com.aeroline.model;

/**
 * Passenger – preserved from original Passenger.java.
 */
public class Passenger {
    public String name   = "";
    public int    age    = 0;
    public char   gender = 'O'; // M | F | O

    public Passenger() {}

    public Passenger(String name, int age, char gender) {
        this.name   = name;
        this.age    = age;
        this.gender = gender;
    }
}
