package org.igniterealtime.openfire.fcmpush;

import org.jivesoftware.database.DbConnectionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Persists push registrations in the {@code ofFcmPushToken} table (see {@code src/main/database}),
 * keyed by {@code (ownerJID, node)}, mirroring the spiffing-plugin's JDBC store pattern.
 */
final class DatabaseTokenStore implements TokenStore {
    private static final String LIST = "SELECT ownerJID, node, fcmToken, createdDate FROM ofFcmPushToken WHERE ownerJID = ?";
    private static final String EXISTS = "SELECT 1 FROM ofFcmPushToken WHERE ownerJID = ? AND node = ?";
    private static final String INSERT = "INSERT INTO ofFcmPushToken (ownerJID, node, fcmToken, createdDate) VALUES (?, ?, ?, ?)";
    private static final String UPDATE = "UPDATE ofFcmPushToken SET fcmToken = ? WHERE ownerJID = ? AND node = ?";
    private static final String DELETE = "DELETE FROM ofFcmPushToken WHERE ownerJID = ? AND node = ?";
    private static final String DELETE_ALL = "DELETE FROM ofFcmPushToken WHERE ownerJID = ?";

    @Override
    public List<PushRegistration> list(String ownerJid) {
        List<PushRegistration> result = new ArrayList<>();
        Connection con = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            con = DbConnectionManager.getConnection();
            pstmt = con.prepareStatement(LIST);
            pstmt.setString(1, ownerJid);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Timestamp created = rs.getTimestamp(4);
                result.add(new PushRegistration(rs.getString(1), rs.getString(2), rs.getString(3), created == null ? null : new Date(created.getTime())));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot read FCM push registrations for owner: " + ownerJid, e);
        } finally {
            DbConnectionManager.closeConnection(rs, pstmt, con);
        }
        return result;
    }

    @Override
    public void save(PushRegistration registration) {
        Connection con = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            con = DbConnectionManager.getConnection();
            pstmt = con.prepareStatement(EXISTS);
            pstmt.setString(1, registration.ownerJid());
            pstmt.setString(2, registration.node());
            rs = pstmt.executeQuery();
            boolean exists = rs.next();
            DbConnectionManager.closeStatement(pstmt);

            if (exists) {
                pstmt = con.prepareStatement(UPDATE);
                pstmt.setString(1, registration.fcmToken());
                pstmt.setString(2, registration.ownerJid());
                pstmt.setString(3, registration.node());
            } else {
                pstmt = con.prepareStatement(INSERT);
                pstmt.setString(1, registration.ownerJid());
                pstmt.setString(2, registration.node());
                pstmt.setString(3, registration.fcmToken());
                Date created = registration.createdDate() == null ? new Date() : registration.createdDate();
                pstmt.setTimestamp(4, new Timestamp(created.getTime()));
            }
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot save FCM push registration for owner: " + registration.ownerJid(), e);
        } finally {
            DbConnectionManager.closeConnection(rs, pstmt, con);
        }
    }

    @Override
    public void delete(String ownerJid, String node) {
        Connection con = null;
        PreparedStatement pstmt = null;
        try {
            con = DbConnectionManager.getConnection();
            pstmt = con.prepareStatement(DELETE);
            pstmt.setString(1, ownerJid);
            pstmt.setString(2, node);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot delete FCM push registration for owner: " + ownerJid, e);
        } finally {
            DbConnectionManager.closeConnection(pstmt, con);
        }
    }

    @Override
    public void deleteAll(String ownerJid) {
        Connection con = null;
        PreparedStatement pstmt = null;
        try {
            con = DbConnectionManager.getConnection();
            pstmt = con.prepareStatement(DELETE_ALL);
            pstmt.setString(1, ownerJid);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot delete FCM push registrations for owner: " + ownerJid, e);
        } finally {
            DbConnectionManager.closeConnection(pstmt, con);
        }
    }
}
