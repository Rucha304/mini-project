
package com.buildsync.test;

import org.mindrot.jbcrypt.BCrypt;
import java.util.Scanner;

public class GeneratePasswordHash {

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        System.out.print("Enter Admin password: ");
        String password = scanner.nextLine();

        String hashedPassword = BCrypt.hashpw(
            password,
            BCrypt.gensalt(12)
        );

        System.out.println("\nGenerated BCrypt Hash:");
        System.out.println(hashedPassword);

        scanner.close();
    }
}
