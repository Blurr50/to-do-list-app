package pages;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

/**
 * To-Dodo List - "Your team list is ready" screen (Swing / WindowBuilder).
 * Images are loaded from the classpath: src/images/dodo.png and src/images/team.png
 * <p>
 * This is the second step of creating a new team. It shows a freshly generated
 * invite code that can be copied and shared, and asks the person creating the
 * team to choose a username and password. Pressing the "Go to team to-do list"
 * button (or Enter in the password field) creates the team with the code on
 * screen together with its first account, signs that account in and opens the
 * team's list.
 * <p>
 * Call {@link #setInviteCode(String)} to show a real code before displaying the
 * page; until then a placeholder code is shown. The page asks the
 * {@link app.AppFrame} it was created with to switch screens.
 *
 * @see app.AppFrame#openInviteReady()
 * @see database.UserDAO#registerNewTeam(String, String, String)
 */
public class InviteReady extends JPanel {

	private static final long serialVersionUID = 1L;

	// Palette
	private static final Color LEFT_BG    = new Color(0xF6, 0xF3, 0xE8);
	private static final Color RIGHT_BG   = new Color(0xFF, 0xFE, 0xF9);
	private static final Color DARK       = new Color(0x37, 0x3B, 0x30);
	private static final Color MUTED      = new Color(0x8A, 0x8D, 0x93);
	private static final Color LIGHT      = new Color(0xA9, 0xAB, 0xB3);
	private static final Color BORDER     = new Color(0xE2, 0xE3, 0xE6);
	private static final Color GOLD       = new Color(0xE0, 0xC9, 0x7F);
	private static final Color GOLD_LINE  = new Color(0xEB, 0xDF, 0xAE);
	private static final Color GOLD_DARK  = new Color(0x6B, 0x5A, 0x2A);

	private static final String FONT = "Segoe UI";

	/** The generated invite code shown on screen. Change with setInviteCode(). */
	private String inviteCode = "67DODO";

	private JPanel contentPane;
	private JLabel lblInviteCode;
	private JTextField txtUsername;
	private JPasswordField txtPassword;


	/**
	 * Builds the page. It starts with the placeholder code {@code "67DODO"} and
	 * empty username and password fields.
	 * <p>
	 * Note that the constructor also sets the frame's title; the frame
	 * replaces it with its own page title when it switches to this page.
	 *
	 * @param frame the application window, used to log in the new user and to
	 *              go back to the join page
	 */
	public InviteReady(app.AppFrame frame) {
		frame.setTitle("To-Dodo List - Invite ready");
		contentPane = new JPanel();
		contentPane.setBackground(RIGHT_BG);
		contentPane.setPreferredSize(new Dimension(1219, 882));
		contentPane.setLayout(null);

		// =============== LEFT PANEL ===============
		JPanel leftPanel = new JPanel();
		leftPanel.setBackground(LEFT_BG);
		leftPanel.setBounds(0, 0, 686, 733);
		leftPanel.setLayout(null);
		contentPane.add(leftPanel);

		JLabel lblLogo = new JLabel("");
		lblLogo.setBounds(18, 13, 52, 52);
		lblLogo.setIcon(scaled("images/dodo.png", 52, 52));
		leftPanel.add(lblLogo);

		JLabel lblBrand = new JLabel("To-Dodo List");
		lblBrand.setForeground(DARK);
		lblBrand.setFont(new Font(FONT, Font.BOLD, 20));
		lblBrand.setBounds(74, 25, 200, 30);
		leftPanel.add(lblBrand);

		JLabel lblTag = new JLabel("GET STUFF DONE!");
		lblTag.setHorizontalAlignment(SwingConstants.CENTER);
		lblTag.setForeground(LIGHT);
		lblTag.setFont(new Font(FONT, Font.BOLD, 9));
		lblTag.setBounds(0, 91, 686, 14);
		leftPanel.add(lblTag);

		JLabel lblHeadline = new JLabel("<html><div style='text-align:center'>Good days start with<br>one small step.</div></html>");
		lblHeadline.setHorizontalAlignment(SwingConstants.CENTER);
		lblHeadline.setForeground(DARK);
		lblHeadline.setFont(new Font(FONT, Font.BOLD, 36));
		lblHeadline.setBounds(0, 108, 686, 100);
		leftPanel.add(lblHeadline);

		JLabel lblSub = new JLabel("A home for your to-dos, your little wins, and everything in between.");
		lblSub.setHorizontalAlignment(SwingConstants.CENTER);
		lblSub.setForeground(new Color(0x5E, 0x61, 0x58));
		lblSub.setFont(new Font(FONT, Font.PLAIN, 13));
		lblSub.setBounds(0, 207, 686, 20);
		leftPanel.add(lblSub);

		JLabel lblIllustration = new JLabel("");
		lblIllustration.setHorizontalAlignment(SwingConstants.CENTER);
		lblIllustration.setIcon(scaled("images/team.png", 304, 306));
		lblIllustration.setBounds(0, 244, 686, 312);
		leftPanel.add(lblIllustration);

		JLabel lblWins = new JLabel("<html><span style='color:#E0C97F'>\u2714</span>&nbsp; Less overwhelm. More little wins.</html>");
		lblWins.setHorizontalAlignment(SwingConstants.CENTER);
		lblWins.setForeground(GOLD_DARK);
		lblWins.setFont(new Font(FONT, Font.BOLD, 10));
		lblWins.setBounds(0, 571, 686, 18);
		leftPanel.add(lblWins);

		JLabel lblRoom = new JLabel("Make room for what matters, one task at a time.");
		lblRoom.setHorizontalAlignment(SwingConstants.CENTER);
		lblRoom.setForeground(MUTED);
		lblRoom.setFont(new Font(FONT, Font.PLAIN, 10));
		lblRoom.setBounds(0, 661, 686, 16);
		leftPanel.add(lblRoom);

		// =============== RIGHT PANEL ===============
		JPanel rightPanel = new JPanel();
		rightPanel.setBackground(RIGHT_BG);
		rightPanel.setBounds(686, 0, 520, 733);
		rightPanel.setLayout(null);
		contentPane.add(rightPanel);

		final int fx = 115;   // form left
		final int fw = 306;   // form width

		JLabel lblCheckBadge = new JLabel("\u2714");
		lblCheckBadge.setHorizontalAlignment(SwingConstants.CENTER);
		lblCheckBadge.setOpaque(true);
		lblCheckBadge.setBackground(LEFT_BG);
		lblCheckBadge.setForeground(GOLD_DARK);
		lblCheckBadge.setFont(new Font(FONT, Font.BOLD, 9));
		lblCheckBadge.setBorder(new LineBorder(LEFT_BG, 1, true));
		lblCheckBadge.setBounds(fx, 77, 16, 16);
		rightPanel.add(lblCheckBadge);

		JLabel lblReady = new JLabel("INVITE READY");
		lblReady.setForeground(GOLD_DARK);
		lblReady.setFont(new Font(FONT, Font.BOLD, 9));
		lblReady.setBounds(fx + 22, 77, 200, 16);
		rightPanel.add(lblReady);

		JLabel lblHeading = new JLabel("<html>Your team list<br>is ready.</html>");
		lblHeading.setVerticalAlignment(SwingConstants.TOP);
		lblHeading.setForeground(DARK);
		lblHeading.setFont(new Font(FONT, Font.BOLD, 28));
		lblHeading.setBounds(fx, 100, fw + 40, 80);
		rightPanel.add(lblHeading);

		JLabel lblShare = new JLabel("<html>Share this code with teammates so they can join your new to-do list.</html>");
		lblShare.setVerticalAlignment(SwingConstants.TOP);
		lblShare.setForeground(new Color(0x6B, 0x6E, 0x66));
		lblShare.setFont(new Font(FONT, Font.PLAIN, 10));
		lblShare.setBounds(fx, 179, fw, 36);
		rightPanel.add(lblShare);

		// ---- Invite code card ----
		JPanel codeCard = new JPanel();
		codeCard.setBackground(LEFT_BG);
		codeCard.setBorder(new LineBorder(GOLD_LINE, 1, true));
		codeCard.setBounds(fx, 230, fw, 123);
		codeCard.setLayout(null);
		rightPanel.add(codeCard);

		JLabel lblCodeCaption = new JLabel("6-character invite code");
		lblCodeCaption.setHorizontalAlignment(SwingConstants.CENTER);
		lblCodeCaption.setForeground(new Color(0x4A, 0x4D, 0x44));
		lblCodeCaption.setFont(new Font(FONT, Font.PLAIN, 9));
		lblCodeCaption.setBounds(0, 13, fw, 14);
		codeCard.add(lblCodeCaption);

		lblInviteCode = new JLabel(inviteCode);
		lblInviteCode.setHorizontalAlignment(SwingConstants.CENTER);
		lblInviteCode.setForeground(DARK);
		lblInviteCode.setFont(new Font(FONT, Font.BOLD, 28));
		lblInviteCode.setBounds(0, 31, fw, 40);
		codeCard.add(lblInviteCode);

		final JButton btnCopyCode = new JButton("\u29C9  Copy code");
		btnCopyCode.setForeground(DARK);
		btnCopyCode.setBackground(Color.WHITE);
		btnCopyCode.setFont(new Font(FONT, Font.BOLD, 10));
		btnCopyCode.setFocusPainted(false);
		btnCopyCode.setBorder(new LineBorder(BORDER, 1, true));
		btnCopyCode.setBounds(16, 78, 274, 31);
		btnCopyCode.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				copyToClipboard(inviteCode);
				flash(btnCopyCode, "Copied!");
			}
		});
		codeCard.add(btnCopyCode);

		// ---- Account details (the team creator picks a username + password) ----
		JLabel lblAccount = new JLabel("Create your login");
		lblAccount.setForeground(DARK);
		lblAccount.setFont(new Font(FONT, Font.BOLD, 12));
		lblAccount.setBounds(fx, 376, fw, 18);
		rightPanel.add(lblAccount);

		JLabel lblUsername = new JLabel("Username");
		lblUsername.setForeground(DARK);
		lblUsername.setFont(new Font(FONT, Font.BOLD, 10));
		lblUsername.setBounds(fx, 402, 147, 14);
		rightPanel.add(lblUsername);

		JLabel lblPassword = new JLabel("Password");
		lblPassword.setForeground(DARK);
		lblPassword.setFont(new Font(FONT, Font.BOLD, 10));
		lblPassword.setBounds(fx + 159, 402, 147, 14);
		rightPanel.add(lblPassword);

		txtUsername = new JTextField();
		txtUsername.setFont(new Font(FONT, Font.PLAIN, 12));
		txtUsername.setBorder(new CompoundBorder(new LineBorder(BORDER, 1, true), new EmptyBorder(0, 10, 0, 10)));
		txtUsername.setBounds(fx, 420, 147, 34);
		rightPanel.add(txtUsername);

		txtPassword = new JPasswordField();
		txtPassword.setFont(new Font(FONT, Font.PLAIN, 12));
		txtPassword.setBorder(new CompoundBorder(new LineBorder(BORDER, 1, true), new EmptyBorder(0, 10, 0, 10)));
		txtPassword.setBounds(fx + 159, 420, 147, 34);
		rightPanel.add(txtPassword);

		JLabel lblRules = new JLabel("At least 3 characters for the username and 6 for the password.");
		lblRules.setForeground(MUTED);
		lblRules.setFont(new Font(FONT, Font.PLAIN, 9));
		lblRules.setBounds(fx, 460, fw, 14);
		rightPanel.add(lblRules);

		// ---- Go to list ----
		JButton btnGo = new JButton("Go to team to-do list  \u2192");
		btnGo.setForeground(DARK);
		btnGo.setBackground(GOLD);
		btnGo.setFont(new Font(FONT, Font.BOLD, 11));
		btnGo.setFocusPainted(false);
		btnGo.setBorder(new LineBorder(GOLD, 1, true));
		btnGo.setBounds(fx, 492, fw, 38);
		btnGo.addActionListener(e -> handleCreate(frame));
		rightPanel.add(btnGo);
		txtPassword.addActionListener(e -> handleCreate(frame)); // pressing Enter continues

		JLabel lblNoWait = new JLabel("No need to wait \u2014 start your first task now.");
		lblNoWait.setHorizontalAlignment(SwingConstants.CENTER);
		lblNoWait.setForeground(MUTED);
		lblNoWait.setFont(new Font(FONT, Font.PLAIN, 10));
		lblNoWait.setBounds(fx, 538, fw, 16);
		rightPanel.add(lblNoWait);

		JLabel lblBack = new JLabel("\u2190   Back to join a list");
		lblBack.setHorizontalAlignment(SwingConstants.CENTER);
		lblBack.setForeground(MUTED);
		lblBack.setFont(new Font(FONT, Font.PLAIN, 10));
		lblBack.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
		lblBack.setBounds(fx, 566, fw, 16);
		lblBack.addMouseListener(new java.awt.event.MouseAdapter() {
			public void mouseClicked(java.awt.event.MouseEvent evt) {
				frame.showPage(app.AppFrame.CREATE_ACCOUNT);
			}
		});
		rightPanel.add(lblBack);

		// ---- Footer ----
		JLabel lblCopy = new JLabel("\u00A9 2026 To-Dodo List");
		lblCopy.setForeground(MUTED);
		lblCopy.setFont(new Font(FONT, Font.PLAIN, 9));
		lblCopy.setBounds(64, 708, 200, 14);
		rightPanel.add(lblCopy);

		JLabel lblPrivacy = new JLabel("Privacy");
		lblPrivacy.setForeground(MUTED);
		lblPrivacy.setFont(new Font(FONT, Font.PLAIN, 9));
		lblPrivacy.setBounds(407, 708, 40, 14);
		rightPanel.add(lblPrivacy);

		JLabel lblTerms = new JLabel("Terms");
		lblTerms.setForeground(MUTED);
		lblTerms.setFont(new Font(FONT, Font.PLAIN, 9));
		lblTerms.setBounds(449, 708, 40, 14);
		rightPanel.add(lblTerms);
		
		JScrollPane scrollPane = new JScrollPane(contentPane);
		scrollPane.setBorder(null);
		scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
		scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		scrollPane.getVerticalScrollBar().setUnitIncrement(16);
		scrollPane.getHorizontalScrollBar().setUnitIncrement(16);
		scrollPane.getViewport().setBackground(RIGHT_BG);

		setLayout(new java.awt.BorderLayout());
		add(scrollPane, java.awt.BorderLayout.CENTER);
	}

	/**
	 * Creates the new team (with the code on screen) and its first account, then opens the team's list.
	 * <p>
	 * The username is trimmed (the password is used as typed) and both are
	 * checked with {@link app.AppFrame#checkNewAccount(String, String)}; a
	 * problem is shown in a message and nothing else happens. The outcomes of
	 * {@link database.UserDAO#registerNewTeam} are then handled like this:
	 * <ul>
	 * <li>username already taken: a message is shown and the fields are kept so
	 * the user can change the name,</li>
	 * <li>invite code already taken (someone registered it in the meantime):
	 * a fresh code replaces the one on screen and the user is asked to click
	 * again,</li>
	 * <li>success: the new account is logged in, the username and password
	 * fields are cleared and the frame opens the team list.</li>
	 * </ul>
	 *
	 * @param frame the application window used to log in the new user
	 */
	private void handleCreate(app.AppFrame frame) {
		String username = txtUsername.getText().trim();
		String password = String.valueOf(txtPassword.getPassword());
		String problem = app.AppFrame.checkNewAccount(username, password);
		if (problem != null) {
			JOptionPane.showMessageDialog(this, problem);
			return;
		}

		database.UserDAO dao = new database.UserDAO();
		switch (dao.registerNewTeam(username, password, inviteCode)) {
		case USERNAME_TAKEN:
			JOptionPane.showMessageDialog(this, "That username is already taken.");
			return;
		case CODE_TAKEN:
			// someone used this code in the meantime: hand out a fresh one
			setInviteCode(dao.generateInviteCode());
			JOptionPane.showMessageDialog(this,
					"That invite code was just taken, so we made you a new one. Click again to continue.");
			return;
		default:
			break;
		}

		model.User user = dao.login(username, password);
		txtUsername.setText("");
		txtPassword.setText("");
		frame.logIn(user);
	}

	/**
	 * Call this to show a real generated code (e.g. from the previous screen).
	 * <p>
	 * The code is shown on the page, copied by the "Copy code" button and used
	 * as the invite code of the team when the account is created.
	 *
	 * @param code the invite code to show, for example one produced by
	 *             {@link database.UserDAO#generateInviteCode()}
	 */
	public void setInviteCode(String code) {
		this.inviteCode = code;
		lblInviteCode.setText(code);
	}

	/**
	 * Puts text on the system clipboard.
	 *
	 * @param text the text to copy
	 * @throws java.awt.HeadlessException if the system has no display or
	 *                                    clipboard available
	 */
	private static void copyToClipboard(String text) {
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
	}

	/**
	 * Briefly shows a message on a button, then restores its original text.
	 * The original text comes back after 1.2 seconds, on the event dispatch
	 * thread.
	 *
	 * @param button  the button to change
	 * @param message the temporary text, for example {@code "Copied!"}
	 */
	private static void flash(final JButton button, String message) {
		final String original = button.getText();
		button.setText(message);
		Timer timer = new Timer(1200, new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				button.setText(original);
			}
		});
		timer.setRepeats(false);
		timer.start();
	}

	/**
	 * Loads an image from the classpath (src/images/...) and scales it smoothly.
	 *
	 * @param path the classpath location without a leading slash, for example
	 *             {@code "images/dodo.png"}
	 * @param w    the width to scale to, in pixels
	 * @param h    the height to scale to, in pixels
	 * @return the scaled icon, or {@code null} if the image cannot be found (a
	 *         message is printed to standard error)
	 */
	private static ImageIcon scaled(String path, int w, int h) {
		java.net.URL url = InviteReady.class.getResource("/" + path);
		if (url == null) {
			System.err.println("Image not found: " + path);
			return null;
		}
		ImageIcon raw = new ImageIcon(url);
		return new ImageIcon(raw.getImage().getScaledInstance(w, h, Image.SCALE_SMOOTH));
	}
}