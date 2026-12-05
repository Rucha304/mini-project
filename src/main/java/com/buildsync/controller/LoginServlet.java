
package com.buildsync.controller;

import com.buildsync.database.DBConnection;
import org.mindrot.jbcrypt.BCrypt;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet("/login")
public class LoginServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest request,
                          HttpServletResponse response)
                          throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        String email = request.getParameter("email");
        String password = request.getParameter("password");

        if (email == null || password == null ||
            email.trim().isEmpty() || password.isEmpty()) {

            response.sendRedirect(
                request.getContextPath() + "/index.html?error=invalid"
            );
            return;
        }

        String sql = "SELECT user_id, full_name, password_hash, role " +
                     "FROM users WHERE email = ? AND status = 'Active'";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email.trim());

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {

                    String storedHash = rs.getString("password_hash");

                    if (storedHash != null &&
                        BCrypt.checkpw(password, storedHash)) {

                        HttpSession session = request.getSession();
                        request.changeSessionId();

                        long nowNano = System.nanoTime();
                        session.setAttribute("userId", rs.getInt("user_id"));
                        session.setAttribute("fullName", rs.getString("full_name"));
                        session.setAttribute("role", rs.getString("role"));
                        session.setAttribute("authNano", nowNano);
                        session.setAttribute("lastStatusCheckNano", nowNano);

                        response.sendRedirect(
                            request.getContextPath() + "/dashboard.html"
                        );

                        return;
                    }
                }

                response.sendRedirect(
                    request.getContextPath() + "/index.html?error=invalid"
                );
            }

        } catch (Exception e) {
            throw new ServletException("Login processing failed.", e);
        }
    }
}
